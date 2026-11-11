# Devir — F3 + Windows (duraklatıldı 2026-11-11)

Kullanıcı "işi durdur, ajanların yaptıklarını bozmadan" dedi. Dal `f3-client`, ev dizini `/home/ismet` (Ubuntu). Push: HTTPS +
gh (SSH 22 bu ağda kapalı; hafıza `push-via-https-gh`). Tek gerçek kaynak `todo.md`.

## Durum (son commit `1e0f691`)
- GitHub'da: `c69beb1`'e kadar (H6, H7, H8a, H9 kurulum, maskeleme ADR-0026, Windows W1+W2 ADR-0027). Birleşik `clean verify`
  exit 0 (kb-core 3233, kb-server 1697, kb-client 1267), gate 0.
- Yerelde, **push edilmedi**: `9b0e6df`, `671ef6c`, `1e0f691` = H8b TUI (çelişki/öneri/etkinlik/bayat ekranları,
  `POST /facts/{id}/verify`, verify/accept-new secret + gizli karakter reddi). Ajanın worktree'sinde tam verify exit 0
  (kb-server 1688, kb-client 1306); `f3-client` üstündeki birleşik hali **doğrulanmadı** (koşu durduruldu).
- Çalışma ağacında commit'siz: 5 `OwnerOnly*` dosyası = NTFS sertleştirmesi (alt öğe sahip kontrolü, dilden bağımsız ACL
  testi, `kb run --file` ACL geri okuma). Hedefli testler yeşil, tam verify yarıda kaldı. Kalan: tam verify → tek
  `fix(secrets): …` commit → bağımsız inceleme. Risk: Windows'ta `kb run --file` geri okuma her zaman reddedebilir
  (üst dizinden miras ACE) — W0'da `on_windows_the_file_is_the_users_only` gösterir.
- `tools/windows-vm/` (commit'siz): dockur/windows 6.06 (digest sabit), `setup.sh`, `winssh.sh`, `oem/install.{bat,ps1}`,
  README. Depolama `/home/ismet/vm/agentkb-win/` (disk, `env` 600, ayrı SSH anahtarı). Konteyner `agentkb-winvm` çalışıyor
  (durdurulmadı). Windows 11 kurulu, SSH açık; araç kurulumu yarıda. Ağ HTTPS'i kurumsal CA ile yeniden imzalıyor
  (`WINVM_CA_CERTS`). Bu VM elle düzeltildi → **otomatik kurulum kanıtı değil**; sıfırlama + temiz kurulum kullanıcı onayıyla.

## Devam sırası
1. Birleşik `f3-client`'i doğrula (ayrı worktree veya ana dizinde, `GIT_CONFIG_GLOBAL` boş dosya) → yeşilse push.
2. NTFS sertleştirmesini bitir (tam verify, commit, inceleme).
3. W0: `tools/windows-vm/winssh.sh 'java -version; git --version; git lfs version; whoami'`; `install.ps1`'e aktivasyon
   yeniden deneme; kullanıcı onayıyla VM sıfırla + temiz kurulum; sonra Windows testleri (`OwnerOnly*`, `KbRunSweepTest`,
   `kb hook`, `./mvnw verify`).
4. W3 `install.ps1` + Görev Zamanlayıcı + `kb.cmd` (java mutlak yolla); W4 Windows'ta tam verify + `kb.exe`.
5. CP5: F3 bitti tanımı ("her işlem TUI'den"), sonra `f3-client` → `main` squash-merge + push.

## Kullanıcı kararları (F3 + W)
- Windows: doğrudan Java (Docker'da ürün yok), F3 ile birlikte, test yerel VM'de (dockur/windows, Wine değil).
- Geri al = eski hali gelsin (Revision); kullanıcının kapattığı bilgi kapalı kalır (tombstone) (ADR-0025 15–16).
- CLI/TUI/GUI yalnız arayüz; core sunucu (ARCHITECTURE §1).
- TUI/GUI tasarımı `.engineering/design/tui-gui-references.md` (noteapp + lazygit/k9s/Obsidian desenleri).

## Bilinen tuzaklar
- zsh `cd` = zoxide: ajanlara `cd` yasak, mutlak yol + `git -C` (hafıza `zoxide-cd-remaps`).
- Sandbox satır içi `GIT_CONFIG_GLOBAL=…` komutunu reddediyor: küçük sarmalayıcı betik kullan; `DocumentLfsTest` onu şart koşar.
- Ajan worktree'leri `main`'den açılıyor: önce `git merge --ff-only f3-client`.
- Aynı ağaçta iki build çakışır; kalite kapısı yazılmakta olan dosyada ara ihlal gösterir.
- Laptop uykusu build'leri asar; 4 saatlik asılı Maven PID ile durdurulur (`pkill -f` kendi kabuğunu öldürür).
