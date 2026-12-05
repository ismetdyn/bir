package io.github.ismetdyn.agentkb.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * ADR-0027 decision 3: the {@code kb run --file} file holds a secret value, so only the user kb
 * runs as may read it. 0600 from its creation on POSIX. On NTFS the user's one ACL entry is given
 * at creation and the file read back as created; a directory of another account is refused, and so
 * is a file system that cannot set the ACL at creation unless the directory already admits only the
 * user. kb run's own directory is made the user's only. The NTFS branch runs on Linux through
 * fakes; the real one runs only on Windows.
 */
class OwnerOnlyFileTest {

    private static final UserPrincipal USER = () -> "ayse";
    private static final UserPrincipal OTHER = () -> "Administrators";
    private static final OwnerOnly.FileAcls USER_ONLY =
            file -> new FakeAcl(USER, List.of(allow(USER)));

    @TempDir Path dir;

    /**
     * An ACL view as Windows keeps it: {@code setAcl} replaces the entries and is recorded; with
     * {@code keeps}, a file system that merges those entries back in.
     */
    private static final class FakeAcl implements AclFileAttributeView {
        private final UserPrincipal owner;
        private List<AclEntry> acl;
        final List<List<AclEntry>> written = new ArrayList<>();
        List<AclEntry> keeps = List.of();

        FakeAcl(UserPrincipal owner, List<AclEntry> acl) {
            this.owner = owner;
            this.acl = List.copyOf(acl);
        }

        @Override
        public String name() {
            return "acl";
        }

        @Override
        public UserPrincipal getOwner() {
            return owner;
        }

        @Override
        public void setOwner(UserPrincipal owner) {
            throw new UnsupportedOperationException("never changed");
        }

        @Override
        public List<AclEntry> getAcl() {
            return acl;
        }

        @Override
        public void setAcl(List<AclEntry> acl) {
            written.add(acl);
            List<AclEntry> now = new ArrayList<>(acl);
            now.addAll(keeps);
            this.acl = List.copyOf(now);
        }
    }

    /** A new file opened as the code opens it: the attributes of every call recorded. */
    private static final class Creator implements OwnerOnly.NewFiles {
        final List<List<FileAttribute<?>>> calls = new ArrayList<>();
        boolean aclAtCreation = true;

        @Override
        public SeekableByteChannel open(Path file, FileAttribute<?>... attributes)
                throws IOException {
            calls.add(List.of(attributes));
            if (attributes.length > 0 && !aclAtCreation) {
                throw new UnsupportedOperationException("'acl:acl' not supported as initial");
            }
            return Files.newByteChannel(
                    file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
    }

    /** icacls as the code calls it: every argument list recorded. */
    private static final class Icacls implements OwnerOnly.Icacls {
        final List<List<String>> calls = new ArrayList<>();

        @Override
        public String run(List<String> args) {
            calls.add(args);
            return "";
        }
    }

    private static AclEntry allow(UserPrincipal who) {
        return AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(who)
                .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                .build();
    }

    private Path file() {
        return dir.resolve("kb-secret-42-7");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void a_posix_file_is_created_0600_with_the_prefix_and_holds_the_value() throws IOException {
        Path file =
                OwnerOnly.writeFile(
                        dir,
                        "kb-secret-42-",
                        ByteBuffer.wrap("s3cr3t".getBytes(StandardCharsets.UTF_8)));

        assertThat(file.getParent()).isEqualTo(dir);
        assertThat(file.getFileName().toString()).matches("kb-secret-42-\\d+");
        assertThat(Files.getPosixFilePermissions(file))
                .isEqualTo(PosixFilePermissions.fromString("rw-------"));
        assertThat(file).hasContent("s3cr3t");
    }

    /** The file is opened new and never through a link planted under its name. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void a_link_in_place_of_the_new_file_is_not_followed() throws IOException {
        Path target = Files.writeString(dir.resolve("target"), "before");
        Files.createSymbolicLink(file(), target);

        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        file(),
                                        USER,
                                        new FakeAcl(USER, List.of()),
                                        (path, attributes) ->
                                                Files.newByteChannel(
                                                        path,
                                                        Set.of(
                                                                StandardOpenOption.CREATE_NEW,
                                                                StandardOpenOption.WRITE,
                                                                LinkOption.NOFOLLOW_LINKS)),
                                        USER_ONLY))
                .isInstanceOf(IOException.class);
        assertThat(target).hasContent("before");
    }

    /**
     * The value goes into the channel that was checked: a name swapped for a link between the check
     * and the write (a junction on Windows) does not lead the value elsewhere.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void the_value_goes_to_the_checked_file_even_if_its_name_is_swapped_after_the_check()
            throws IOException {
        Path target = Files.writeString(dir.resolve("target"), "before");
        Creator creator = new Creator();
        SeekableByteChannel channel =
                OwnerOnly.openAclFile(
                        file(),
                        USER,
                        new FakeAcl(USER, List.of()),
                        creator,
                        checked -> {
                            AclFileAttributeView view = USER_ONLY.of(checked);
                            Files.delete(checked);
                            Files.createSymbolicLink(checked, target);
                            return view;
                        });

        OwnerOnly.writeTo(
                file(), channel, ByteBuffer.wrap("s3cr3t".getBytes(StandardCharsets.UTF_8)));

        assertThat(target).hasContent("before");
    }

    @Test
    void an_ntfs_file_gets_the_users_one_entry_at_creation() throws IOException {
        Creator creator = new Creator();
        FakeAcl dirAcl = new FakeAcl(USER, List.of());
        FakeAcl fileAcl = new FakeAcl(USER, List.of(allow(USER)));

        OwnerOnly.openAclFile(file(), USER, dirAcl, creator, file -> fileAcl).close();

        assertThat(creator.calls).hasSize(1);
        FileAttribute<?> acl = creator.calls.getFirst().getFirst();
        assertThat(acl.name()).isEqualTo("acl:acl");
        assertThat(acl.value()).isEqualTo(List.of(allow(USER)));
        assertThat(fileAcl.written).isEmpty();
        assertThat(dirAcl.written).as("the directory is never changed").isEmpty();
    }

    /**
     * The JDK hides the inherited flag, so the ACL as created is judged by what it grants: an entry
     * the directory passed on to the user, or a deny, keeps the file; an allow for another account
     * (a %TEMP% passes on SYSTEM and Administrators) or an ACL without the user's entry (a null
     * DACL reads back empty and admits everyone) deletes it.
     */
    @Test
    void the_read_back_acl_is_judged_by_what_it_grants_not_by_where_it_came_from()
            throws IOException {
        AclEntry inheritedForUser =
                AclEntry.newBuilder()
                        .setType(AclEntryType.ALLOW)
                        .setPrincipal(USER)
                        .setPermissions(AclEntryPermission.READ_DATA)
                        .build();
        AclEntry denyOther =
                AclEntry.newBuilder()
                        .setType(AclEntryType.DENY)
                        .setPrincipal(OTHER)
                        .setPermissions(AclEntryPermission.READ_DATA)
                        .build();

        assertThat(keeps(List.of(allow(USER)))).isTrue();
        assertThat(keeps(List.of(allow(USER), inheritedForUser)))
                .as("the user's own inherited entry")
                .isTrue();
        assertThat(keeps(List.of(allow(USER), denyOther))).as("a deny").isTrue();
        assertThat(keeps(List.of(allow(USER), allow(OTHER)))).as("another account").isFalse();
        assertThat(keeps(List.of(inheritedForUser))).as("without the user's entry").isFalse();
        assertThat(keeps(List.of())).as("empty, as a null DACL reads").isFalse();
    }

    private boolean keeps(List<AclEntry> asCreated) throws IOException {
        try {
            OwnerOnly.openAclFile(
                            file(),
                            USER,
                            new FakeAcl(USER, List.of()),
                            new Creator(),
                            created -> new FakeAcl(USER, asCreated))
                    .close();
            Files.delete(file());
            return true;
        } catch (IOException e) {
            assertThat(e).hasMessageContaining("deleted");
            assertThat(dir).isEmptyDirectory();
            return false;
        }
    }

    @Test
    void a_directory_of_another_account_is_refused_before_anything_is_created() {
        Creator creator = new Creator();

        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        file(),
                                        USER,
                                        new FakeAcl(OTHER, List.of(allow(USER))),
                                        creator,
                                        USER_ONLY))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("another account");
        assertThat(creator.calls).isEmpty();
    }

    /** Without the ACL at creation the file inherits the dir's: only a dir of the user alone. */
    @Test
    void without_an_acl_at_creation_only_a_directory_of_the_user_alone_is_used()
            throws IOException {
        Creator creator = new Creator();
        creator.aclAtCreation = false;

        OwnerOnly.openAclFile(
                        file(), USER, new FakeAcl(USER, List.of(allow(USER))), creator, USER_ONLY)
                .close();

        assertThat(file()).exists();
        assertThat(creator.calls).hasSize(2);
        assertThat(creator.calls.get(1)).isEmpty();
        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        dir.resolve("kb-secret-42-8"),
                                        USER,
                                        new FakeAcl(USER, List.of(allow(USER), allow(OTHER))),
                                        creator,
                                        USER_ONLY))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("cannot set an ACL");
    }

    /** The JDK reads a null DACL, which admits everyone, as an empty ACL. */
    @Test
    void without_an_acl_at_creation_a_directory_whose_acl_reads_empty_is_refused() {
        Creator creator = new Creator();
        creator.aclAtCreation = false;

        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        file(),
                                        USER,
                                        new FakeAcl(USER, List.of()),
                                        creator,
                                        USER_ONLY))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("cannot set an ACL");
        assertThat(creator.calls).hasSize(1);
        assertThat(dir).isEmptyDirectory();
    }

    /**
     * An account the directory lets in at creation may open a handle that outlives any later change
     * to the ACL and read the value once written, so the file is refused as created, not repaired.
     */
    @Test
    void an_ntfs_file_another_account_got_at_creation_is_deleted_not_repaired() {
        Creator creator = new Creator();
        FakeAcl fileAcl = new FakeAcl(USER, List.of(allow(USER), allow(OTHER)));

        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        file(),
                                        USER,
                                        new FakeAcl(USER, List.of()),
                                        creator,
                                        file -> fileAcl))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("deleted");
        assertThat(fileAcl.written).isEmpty();
        assertThat(creator.calls).hasSize(1);
        assertThat(dir).isEmptyDirectory();
    }

    /**
     * kb run's own directory gets the user's one entry, inherited by the files made in it, and the
     * parent's inheritance cut, as the server does for the data dir.
     */
    @Test
    void a_run_directory_of_the_user_gets_the_users_one_entry_and_its_inheritance_cut()
            throws IOException {
        FakeAcl acl = new FakeAcl(USER, List.of(allow(USER), allow(OTHER)));
        Icacls icacls = new Icacls();

        OwnerOnly.restrictDirectory(dir, USER, acl, icacls);

        assertThat(acl.getAcl())
                .containsExactly(
                        AclEntry.newBuilder(allow(USER))
                                .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
                                .build());
        assertThat(icacls.calls).containsExactly(List.of(dir.toString(), "/inheritance:r"));
    }

    @Test
    void a_run_directory_of_another_account_is_refused_untouched() {
        FakeAcl acl = new FakeAcl(OTHER, List.of(allow(OTHER)));
        Icacls icacls = new Icacls();

        assertThatThrownBy(() -> OwnerOnly.restrictDirectory(dir, USER, acl, icacls))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("another account");
        assertThat(acl.written).isEmpty();
        assertThat(icacls.calls).isEmpty();
    }

    /** Fail closed: a failing icacls stops the run instead of leaving inheritance on. */
    @Test
    void a_failing_icacls_fails_the_run_directory() {
        FakeAcl acl = new FakeAcl(USER, List.of());

        assertThatThrownBy(
                        () ->
                                OwnerOnly.restrictDirectory(
                                        dir,
                                        USER,
                                        acl,
                                        args -> {
                                            throw new IOException("icacls.exe failed with exit 5");
                                        }))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("exit 5");
    }

    /** Where the file system merges another account back in, the run stops. */
    @Test
    void a_run_directory_that_still_lets_another_account_in_is_refused() {
        FakeAcl acl = new FakeAcl(USER, List.of());
        acl.keeps = List.of(allow(OTHER));

        assertThatThrownBy(() -> OwnerOnly.restrictDirectory(dir, USER, acl, new Icacls()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("still lets other accounts in");
    }

    @Test
    void a_run_directory_in_a_plain_directory_of_the_user_is_accepted() throws IOException {
        Path run = Files.createDirectory(dir.resolve("run"));

        OwnerOnly.requireOwnPlainDirectory(run, USER, USER_ONLY);
    }

    /**
     * Another account could swap kb run's directory for a link if the data dir were its own or let
     * it in.
     */
    @Test
    void a_run_directory_under_a_data_dir_of_another_account_or_open_to_one_is_refused()
            throws IOException {
        Path run = Files.createDirectory(dir.resolve("run"));

        for (FakeAcl parent :
                List.of(
                        new FakeAcl(OTHER, List.of(allow(USER))),
                        new FakeAcl(USER, List.of(allow(USER), allow(OTHER))),
                        new FakeAcl(USER, List.of()))) {
            assertThatThrownBy(
                            () ->
                                    OwnerOnly.requireOwnPlainDirectory(
                                            run,
                                            USER,
                                            path -> path.equals(dir) ? parent : USER_ONLY.of(path)))
                    .as(parent.getOwner().getName() + " " + parent.getAcl())
                    .isInstanceOf(IOException.class)
                    .hasMessageContaining(dir.toString())
                    .hasMessageContaining("another account");
        }
    }

    /**
     * Read back by its path, the file must still be the one kb made: one of another account means
     * the name leads elsewhere now (a directory swapped for a junction).
     */
    @Test
    void an_ntfs_file_of_another_account_when_read_back_is_deleted_and_refused() {
        Creator creator = new Creator();

        assertThatThrownBy(
                        () ->
                                OwnerOnly.openAclFile(
                                        file(),
                                        USER,
                                        new FakeAcl(USER, List.of()),
                                        creator,
                                        file -> new FakeAcl(OTHER, List.of(allow(USER)))))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("belongs to another account")
                .hasMessageContaining("deleted");
        assertThat(dir).isEmptyDirectory();
    }

    /** A symlink stands in for a junction: kb run's directory that leads elsewhere is refused. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void a_run_directory_that_is_a_link_is_refused() throws IOException {
        Path elsewhere = Files.createDirectory(dir.resolve("elsewhere"));
        Path run = Files.createSymbolicLink(dir.resolve("run"), elsewhere);

        assertThatThrownBy(() -> OwnerOnly.requireOwnPlainDirectory(run, USER, USER_ONLY))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("link or junction");
    }

    /**
     * ADR-0027 decision 3 on NTFS, run on the Windows test machine (W0): kb run's own directory,
     * made under a %TEMP% that passes SYSTEM and Administrators on, and the file in it are the
     * user's only.
     */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void on_windows_the_run_directory_and_its_file_are_the_users_only() throws IOException {
        Path run = OwnerOnly.directory(dir.resolve("run"));
        Path file =
                OwnerOnly.writeFile(
                        run,
                        "kb-secret-42-",
                        ByteBuffer.wrap("s3cr3t".getBytes(StandardCharsets.UTF_8)));

        UserPrincipal owner = Files.getOwner(dir);
        assertThat(Files.getOwner(run)).isEqualTo(owner);
        assertThat(file.getParent()).isEqualTo(run);
        assertThat(file).hasContent("s3cr3t");
        for (Path path : List.of(run, file)) {
            assertThat(Files.getFileAttributeView(path, AclFileAttributeView.class).getAcl())
                    .as(path.toString())
                    .extracting(AclEntry::principal)
                    .containsOnly(owner);
        }
    }
}
