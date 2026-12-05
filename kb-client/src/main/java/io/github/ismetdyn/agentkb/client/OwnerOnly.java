package io.github.ismetdyn.agentkb.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * A new file only the user kb runs as may read, for {@code kb run --file} (docs/SECRETS.md §3,
 * ADR-0027 decision 3). It is opened once, new and not through a link, and the value goes into that
 * one channel, so the path is never resolved again between the check and the write. 0600 from its
 * creation on POSIX. On NTFS the file goes to kb run's own directory ({@link #directory}), which
 * must belong to that user and lets only the user in; the file gets the user's one ACL entry at its
 * creation, and Windows adds the directory's inheritable entries, so the file is read back before a
 * value is written and deleted if they let another account in. Where the ACL cannot be set at
 * creation the file inherits the directory's, so only one that admits the user alone is used, and
 * not one whose ACL reads empty. A file system with neither is refused. The directory counterpart
 * is the server's {@code OwnerOnly}: kb may depend only on kb-api (ARCHITECTURE §2), so the rule
 * (icacls included) is written twice and both copies are tested.
 */
final class OwnerOnly {

    private static final FileAttribute<Set<PosixFilePermission>> POSIX_FILE =
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
    private static final String ACL_ATTRIBUTE = "acl:acl";
    private static final Set<OpenOption> NEW_FILE =
            Set.of(
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS);
    private static final Duration ICACLS_TIMEOUT = Duration.ofSeconds(60);
    private static final SecureRandom RANDOM = new SecureRandom();

    private OwnerOnly() {}

    /** A new file opened for writing, with these attributes at its creation; a test seam. */
    @FunctionalInterface
    interface NewFiles {
        SeekableByteChannel open(Path file, FileAttribute<?>... attributes) throws IOException;
    }

    /** The ACL view of a file kb made, links not followed; a seam for the tests. */
    @FunctionalInterface
    interface FileAcls {
        AclFileAttributeView of(Path file) throws IOException;
    }

    /** icacls.exe with these arguments; its output, or an IOException unless it exits 0. */
    @FunctionalInterface
    interface Icacls {
        String run(List<String> args) throws IOException;
    }

    /**
     * Writes {@code value} to a new file in {@code dir}; a file that fails on the way is deleted.
     *
     * @param prefix the start of the file name; a random part follows
     */
    static Path writeFile(Path dir, String prefix, ByteBuffer value) throws IOException {
        Path file = dir.resolve(prefix + Long.toUnsignedString(RANDOM.nextLong()));
        NewFiles files = (path, attributes) -> Files.newByteChannel(path, NEW_FILE, attributes);
        SeekableByteChannel channel;
        if (dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            channel = files.open(file, POSIX_FILE);
        } else {
            AclFileAttributeView dirAcl =
                    Files.getFileAttributeView(dir, AclFileAttributeView.class);
            if (dirAcl == null) {
                throw new IOException(
                        dir
                                + " is on a file system with neither POSIX permissions nor ACLs, so"
                                + " kb cannot write a secret value there for the owner alone.");
            }
            channel =
                    openAclFile(
                            file,
                            user(dir),
                            dirAcl,
                            files,
                            path ->
                                    Files.getFileAttributeView(
                                            path,
                                            AclFileAttributeView.class,
                                            LinkOption.NOFOLLOW_LINKS));
        }
        writeTo(file, channel, value);
        return file;
    }

    /** Into the channel opened and checked, never by its path again; closed, deleted on failure. */
    static void writeTo(Path file, SeekableByteChannel channel, ByteBuffer value)
            throws IOException {
        try (channel) {
            while (value.hasRemaining()) {
                channel.write(value);
            }
        } catch (IOException | RuntimeException e) {
            deleteAfter(file, e);
            throw e;
        }
    }

    /** Opens the new {@code file}, its directory and ACL checked; refused files are deleted. */
    static SeekableByteChannel openAclFile(
            Path file,
            UserPrincipal user,
            AclFileAttributeView dirAcl,
            NewFiles files,
            FileAcls acls)
            throws IOException {
        Path dir = file.getParent();
        if (!dirAcl.getOwner().equals(user)) {
            throw new IOException(dir + " belongs to another account than the one kb runs as.");
        }
        FileAttribute<List<AclEntry>> userOnly = userOnly(user);
        SeekableByteChannel channel;
        try {
            channel = files.open(file, userOnly);
        } catch (UnsupportedOperationException e) {
            if (!admitsOnly(dirAcl.getAcl(), user)) {
                throw new IOException(
                        "this file system cannot set an ACL on a new file, and "
                                + dir
                                + " admits others.",
                        e);
            }
            return files.open(file);
        }
        return requireOnly(file, channel, user, userOnly.value(), acls);
    }

    /**
     * Windows merges the directory's inheritable entries into an ACL given at creation unless that
     * ACL is marked protected, which the JDK cannot do. Setting the ACL again would not help: an
     * account let in from creation on may already hold a handle that outlives the change and later
     * reads the value. So the file is read back as created and kept only if no other account is let
     * in. The JDK hides the inherited flag, so the check is on what an entry grants, not on where
     * it came from; it also hides the SID, and account names are localised, so SYSTEM and
     * Administrators cannot be told apart from others and are refused like them.
     */
    private static SeekableByteChannel requireOnly(
            Path file,
            SeekableByteChannel channel,
            UserPrincipal user,
            List<AclEntry> given,
            FileAcls acls)
            throws IOException {
        try {
            AclFileAttributeView view = acls.of(file);
            // A file of another account is not the one kb made: its name leads elsewhere now.
            if (!view.getOwner().equals(user)) {
                throw new IOException(
                        "the file kb made for the secret value belongs to another account when"
                                + " read back, so it was deleted.");
            }
            List<AclEntry> held = view.getAcl();
            if (held.containsAll(given) && admitsOnly(held, user)) {
                return channel;
            }
            throw new IOException(
                    "the file kb made for the secret value let in other accounts than the user's"
                            + " own (its directory passes them on), so it was deleted.");
        } catch (IOException | RuntimeException e) {
            try {
                channel.close();
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }
            deleteAfter(file, e);
            throw e;
        }
    }

    private static void deleteAfter(Path file, Exception failure) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException cleanup) {
            failure.addSuppressed(cleanup);
        }
    }

    /**
     * kb run's own directory on NTFS, made if missing, as the server makes the data dir: refused if
     * its parent (the data dir) or itself belongs to another account, or if it is a link or
     * junction; else the user's one entry, inherited by what is made in it, and the parent's
     * inheritance cut ({@code icacls /inheritance:r}) so a later grant on the parent cannot reach
     * in.
     */
    static Path directory(Path dir) throws IOException {
        Files.createDirectories(dir);
        UserPrincipal user = user(dir);
        requireOwnPlainDirectory(
                dir,
                user,
                path ->
                        Files.getFileAttributeView(
                                path, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS));
        AclFileAttributeView acl =
                Files.getFileAttributeView(
                        dir, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
        if (acl == null) {
            throw new IOException(
                    dir
                            + " is on a file system without ACLs, so kb cannot keep a secret value"
                            + " there for the owner alone.");
        }
        restrictDirectory(dir, user, acl, OwnerOnly::icacls);
        return dir;
    }

    /**
     * The parent must be the user's and let no other account in, or another account could swap
     * {@code dir} for a link; and {@code dir} must be a directory itself, not a link or junction to
     * one elsewhere.
     */
    static void requireOwnPlainDirectory(Path dir, UserPrincipal user, FileAcls acls)
            throws IOException {
        Path parent = dir.toAbsolutePath().getParent();
        AclFileAttributeView parentAcl = acls.of(parent);
        if (parentAcl == null
                || !parentAcl.getOwner().equals(user)
                || !admitsOnly(parentAcl.getAcl(), user)) {
            throw new IOException(
                    parent
                            + " belongs to another account than the one kb runs as or lets one in;"
                            + " kb keeps a secret value only under a directory of its own user.");
        }
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)
                || !dir.toRealPath().equals(parent.toRealPath().resolve(dir.getFileName()))) {
            throw new IOException(
                    dir
                            + " is a link or junction, not a directory of its own; kb does not follow it.");
        }
    }

    static void restrictDirectory(
            Path dir, UserPrincipal user, AclFileAttributeView acl, Icacls icacls)
            throws IOException {
        if (!acl.getOwner().equals(user)) {
            throw new IOException(
                    dir
                            + " belongs to another account than the one kb runs as; kb keeps a"
                            + " secret value only in a directory of its own user.");
        }
        acl.setAcl(
                List.of(
                        AclEntry.newBuilder()
                                .setType(AclEntryType.ALLOW)
                                .setPrincipal(user)
                                .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                                .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
                                .build()));
        icacls.run(List.of(dir.toString(), "/inheritance:r"));
        if (!admitsOnly(acl.getAcl(), user)) {
            throw new IOException(
                    dir + " still lets other accounts in after kb gave it to its user alone.");
        }
    }

    /** icacls.exe from SystemRoot, without a shell; fails closed on a non-zero exit or overrun. */
    private static String icacls(List<String> args) throws IOException {
        // An absolute path from SystemRoot: a bare icacls would be looked up in the PATH.
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot == null || systemRoot.isBlank()) {
            throw new IOException(
                    "SystemRoot is not set, so icacls.exe cannot be found and kb run's directory"
                            + " cannot be made owner-only");
        }
        Path exe = Path.of(systemRoot, "System32", "icacls.exe");
        List<String> command = new ArrayList<>();
        command.add(exe.toString());
        command.addAll(args);
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        CompletableFuture<String> output = CompletableFuture.supplyAsync(() -> read(process));
        try {
            if (!process.waitFor(ICACLS_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new IOException("icacls.exe did not finish within " + ICACLS_TIMEOUT);
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("icacls.exe was interrupted", e);
        }
        if (process.exitValue() != 0) {
            throw new IOException("icacls.exe failed with exit " + process.exitValue());
        }
        return output.join();
    }

    // ISO-8859-1 maps every byte; the output is only passed on.
    private static String read(Process process) {
        try (InputStream in = process.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static UserPrincipal user(Path path) throws IOException {
        return path.getFileSystem()
                .getUserPrincipalLookupService()
                .lookupPrincipalByName(System.getProperty("user.name"));
    }

    /**
     * True when no entry but the user's grants anything: an entry passed on to the user, or a deny,
     * is harmless; an allow for any other account is not. An empty ACL is false: the JDK reads a
     * null DACL, which admits everyone, as empty.
     */
    static boolean admitsOnly(List<AclEntry> acl, UserPrincipal user) {
        return !acl.isEmpty()
                && acl.stream()
                        .allMatch(
                                entry ->
                                        entry.type() != AclEntryType.ALLOW
                                                || entry.principal().equals(user));
    }

    private static FileAttribute<List<AclEntry>> userOnly(UserPrincipal user) {
        List<AclEntry> acl =
                List.of(
                        AclEntry.newBuilder()
                                .setType(AclEntryType.ALLOW)
                                .setPrincipal(user)
                                .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                                .build());
        return new FileAttribute<>() {
            @Override
            public String name() {
                return ACL_ATTRIBUTE;
            }

            @Override
            public List<AclEntry> value() {
                return acl;
            }
        };
    }
}
