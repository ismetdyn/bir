# İstemciler: REST API, CLI, TUI, masaüstü GUI (v0.3)

Tek API, çok istemci. Ajanlar MCP kullanır; sen CLI/TUI ve masaüstü GUI kullanırsın. Hepsi aynı yazma politikasından geçer;
senin yazdıkların `user` kaynaklıdır (en yüksek güven).

## 1. REST API v1 (`/api/v1`)

F2'de yalnız şu alt küme çıkar (ADR-0022): `GET/PUT /secrets/{id}`, `POST /revert`, `POST /sync`, `POST /restore`,
`GET /check`, `POST /signals/imported-memories` (yeni; tabloda yok). Kalanı F3'tedir (`/signals*` ve `/curator/*` F4'e kalır: ADR-0025 karar 14); DTO'lar F3'te `kb-api` modülüne girer.

| Metot | Yol | Ne |
|---|---|---|
| GET | `/search?q=&type=&env=&limit=` | Arama (güncel önce, geçmiş işaretli); `limit` 1–20, varsayılan 8 (ADR-0017); yanıtta `more` kesilen sayıyı verir |
| GET | `/entities/{id}` | Varlık: `Accept`'te kalitesi 0'dan büyük ve JSON'unkinden düşük olmayan `text/markdown` → `MarkdownView`, değilse JSON (fact ve ilişki id'leriyle): güncel fact'ler, ilişkiler, secret adları, geçmiş. Bilinmeyen id 404 |
| GET | `/entities?type=&limit=` | Gözatma: aramasız bütün varlıklar (`id`, `type`, `status`, tek satır `summary`, `updatedAt`), id sırasıyla, arşivliler sonda ve işaretli (değişmez 12); `type` tür anahtarı ya da etiketi, büyük/küçük harf fark etmez (`/search` gibi); `limit` varsayılan 50, en çok 500; `more` kesilen sayı |
| GET | `/schema` | Şema, `kb_schema` ile aynı kaynak (`schema/*.yaml`): varlık türleri (`key`, `label`, `operational`), fact anahtarları (`multi`: metin anahtarı hep çok değerli; `validator`, `allowed` enum değerleri, `kind`, `target`), ilişki türleri (`type`, `description`, `synonyms`). İstemci şemayı kopyalamaz |
| POST | `/entities` `{id,type,facts?,relations?}` · PATCH `/entities/{id}` `{aliases?,summary?}` | Yeni varlık (fact'siz de olur: `kb add <tür> <id>`; yeni 201, bilinen 200); alias (en çok 20) ve özet |
| POST | `/entities/{id}/facts` `{facts}` | Fact ekle/değiştir (değişen eski fact kapanır) |
| POST | `/facts/{id}/close` | Fact'i kapat (silme yok) |
| POST | `/facts/{id}/verify` | "Doğruladım": açık fact'in saklı anahtar, değer ve ortamı `user` olarak yeniden yazılır (tek parti, Episode yok; ADR-0022 #22, ADR-0025 karar 19); kapalı ya da çelişki bekleyen fact ipuçlu ret |
| POST | `/entities/{id}/relations` `{relations}` · POST `/relations/{id}/close` | İlişki |
| POST | `/entities/{id}/archive` · POST `/entities/{id}/unarchive` | Arşivle, arşivden çıkar (geri alınabilir; tekrarı ipuçlu ret) |
| POST | `/cypher` `{query}` | Salt okunur sorgu (`CypherGuard`; `kb_cypher` gibi en çok 200 satır ve 8.000 karakter, `truncated`; çalışırken hata veren ya da 5 sn'yi aşan sorgu 400) |
| GET | `/conflicts?limit=` · POST `/conflicts/{id}/resolve` `{resolution}` | Çelişkiler (`accept-new` / `keep-old`) |
| GET | `/proposals?limit=` · POST `/proposals/{id}/accept` · POST `/proposals/{id}/reject` `{note?}` | Öneriler (karar, kural, arşiv, şema); açıklar önce |
| GET | `/signals?status=&kind=` · POST `/signals/{id}/reopen` | Sinyaller; atılanlar (hiçbir şey üretmeden kapananlar) ve yeniden açma |
| GET | `/activity?source=&batch=&since=&limit=` | Son yazmalar, parti başına bir satır, yeniden eskiye; `limit` varsayılan 50, en çok 500 |
| GET | `/activity/{batch}?limit=` | Tek parti: aktivite satırı, açtığı/kapattığı/değiştirdiği kayıtlar (`changes`: `change`, `kind`, `id`, `entity`, `key`, `env`, `/search` parçası gibi kesilen tek satır `value`, `source`; secret değeri hiç yok), `revertible` ve `blockedBy` (önce geri alınacak sonraki partiler; şema kabulü hiç geri alınmaz); `limit` varsayılan 50, en çok 500; bilinmeyen ya da geri alınmış parti 404 `{error, hint}` |
| POST | `/revert` | `{batch}` |
| GET | `/secrets?prefix=&limit=` | Secret listesi (ad, ortam, placeholder, bu bilgisayarda değeri var mı; değer yok); `limit` varsayılan 50, en çok 500 |
| PUT | `/secrets/{id}` | Değeri yaz (`kb secret set`); değer bu bilgisayardan çıkmaz |
| GET | `/secrets/{id}` | Değer; sadece `kb run` ve `kb secret show` kullanır |
| PUT · PATCH · DELETE | `/uploads/{sha}` | Sürdürülebilir yükleme (ADR-0025 karar 1): `PUT` + `Upload-Length` başlatır/offset verir, `PATCH` (`application/offset+octet-stream`, ≤ 1 MiB) `Upload-Offset`'ten devam eder, `DELETE` iptal eder |
| POST | `/documents` `{sha256,name,about?,origin?,replaces?}` | Yüklemeyi tamamla: hash ve secret taraması, `blobs/`'a yazar, `Document` düğümü |
| GET | `/documents?limit=` · `/documents/{id}` | Doküman listesi (en yeni önce, `limit` varsayılan 50, en çok 500; `{documents, more}`) · üst bilgi, blob'un mutlak yolu ve `about` (bilinmeyen id → 404 `{error, hint}`) |
| POST | `/scan` | `{path}` tarama (yalnız `allowed-roots` altı). Yazma kuralının istisnası: kaynak `scan`, kendi `kind=scan` Episode'u (ADR-0023 #3; ADR-0025 karar 9), çünkü USER kaynaklı tarama yüksek güvenli değerleri ezebilirdi |
| GET | `/stale?days=&limit=` | Bayat liste |
| POST | `/sync` · POST `/restore` · GET `/doctor` · GET `/eval` · GET `/check` | Bakım. `/doctor` → `{ok, checks: [{name, ok, hint}]}`: `git`, `git-lfs`, `repo`, `lfs-filter`, `data-dir`; ipucu yalnız başarısızda, yol vermez |
| GET | `/curator/should-run` · GET `/curator/runs` | Küratör |

## 2. CLI (`kb`)

| Komut | Ne |
|---|---|
| `kb init` | Dizinler (veri dizini 0700), `~/kb` reposu (oluştur ya da klonla), şema |
| `kb ? <sorgu>` | Hızlı kontrol: var mı, tek satırda ana bilgiler |
| `kb search <sorgu> [--type] [--env] [--limit]` (takma ad `kb find`) · `kb show <id> [--json]` · `kb cypher <sorgu>` | Arama, kayıt detayı (sunucunun Markdown'ı olduğu gibi; `--json` fact ve ilişki id'leriyle JSON görünümü), salt okunur sorgu (sütunlar sekmeyle ayrılır; hücredeki `\`, sekme ve satır sonu `\\`, `\t`, `\n` yazılır; kesilme notu stderr'e) |
| `kb add <tür> <id>` · `kb edit <id> [--alias <ad>]… \| [--clear-aliases] [--summary <metin>]` · `kb archive <id>` · `kb unarchive <id>` | Varlık (`--alias` verilirse listenin yerini alır, `--clear-aliases` listeyi boşaltır; ikisi birlikte verilemez) |
| `kb fact set <id> <anahtar> <değer> [--env]` · `kb fact close <factId>` | Fact |
| `kb rel add <id> <tür> <hedef>` · `kb rel close <relId>` | İlişki |
| `kb conflicts` · `kb resolve <id> accept-new\|keep-old` | Çelişkiler |
| `kb proposals` · `kb accept <id>` · `kb reject <id> -m "..."` | Öneriler |
| `kb activity [--source agent\|scan\|curator] [--batch <id>] [--since <zaman>] [--limit <n>]` · `kb revert --batch <id>` | Aktivite ve geri alma. Partinin açtığı ve hâlâ ona ait Secret değeriyle silinir, çıktı sayısını verir. `kb secret set` ile değer yazılan Secret kullanıcıya geçer ve geri almada kalır (ADR-0022 karar 39) |
| `kb scan <yol>` | Tarama |
| `kb doc add <dosya> [--name <ad>] [--about <id>] [--origin <url>] [--replaces <docId>]` · `kb doc list [--limit <n>]` · `kb doc show <docId>` | Doküman deposu (bkz. SPEC §6.7). Yükleme byte offset'li ve sürdürülebilir; yeniden çalıştırma sunucunun bildirdiği offset'ten devam eder, istemci durum tutmaz. Protokol: ADR-0025 karar 1. İstemci sha256'yı akışla hesaplar, en çok 1 MiB'lık parçalar gönderir; yükleme sırasında değişen dosya 1 ile reddedilir (kısalırsa istemci, içerik değişirse sunucunun 422'si). `PUT`'tan sonra bağlantı koparsa ya da `PATCH`/`POST` zaman aşımına uğrarsa çıkış 3 ve "connection lost during upload" mesajı; aynı komut devam ettirir. `POST /documents` dosya boyuyla büyüyen daha uzun bir süre bekler (sunucu tüm dosyayı hash'ler ve tarar). Yalnız normal dosya kabul edilir (FIFO, aygıt, dizin 1 ile reddedilir); dosya adı çıktıda kontrol karakterlerinden arındırılır. Sunucunun `Upload-Offset`'i 0'ın altında, dosya boyunun üstünde ya da `PATCH` sonrası ilerlemiyorsa 1 ile durur, başka istek atılmaz. `--name` verilmezse dosya adı gider; `--about` tek id alır, ek konu için komut yeniden çalıştırılır (aynı içerik yeni `ABOUT` kenarı açar). `--replaces` yeni dokümanı eskisine `SUPERSEDES` ile bağlar. Sıkıştırılmış dosyada secret taraması yapılamaz, komut uyarır (zip/docx/xlsx, gzip, PDF, 7z, xz, zstd, bzip2 imzası; ekleme başarılıysa stderr'e tek satır, çıkış kodu değişmez) |
| `kb secret set <id>` · `kb secret show <id>` · `kb secret list [--prefix <id>] [--limit <n>]` | Secret (set maskeli giriş; show sadece insan için; list id, placeholder ve bu bilgisayarda değer olup olmadığını verir, değeri asla). F2'de set ve show çıktı (`GET/PUT /secrets/{id}`); `kb secret list` (`GET /secrets?prefix=`) F3 H6'da. `rm` için uç ve silme politikası tanımlı değil (SPEC değişmez 5); tanımlanana kadar yok |
| `kb hook <session-start\|user-prompt-submit\|post-tool-use> [claude\|codex]` | Claude Code ve Codex hook komutu (ADR-0027 karar 4): stdin'deki hook JSON'unu `POST /hooks/<olay>?client=`'e taşır, 2xx cevabı yazdırır. Hook'lar kapalıysa (`KB_HOOKS=off`), olay bilinmiyorsa, adres bu bilgisayar değilse, sunucu kapalı, hatalı ya da stdin okuma dahil 2 sn bütçeyi aşarsa boş çıktı ve 0 (fail-open). Proxy kullanılmaz. Hook ayarında mutlak yolla çağrılır (`integrations/*/setup.md`) |
| `kb run --env AD=kb:secret/<id> [--file AD=…] -- <komut>` | Placeholder'ı ortam değişkenine çözüp komutu çalıştırır (bkz. SECRETS.md) |
| `kb sync` · `kb restore [--at <commit>]` | Anlık görüntü, senkron, geri yükleme. Anlık görüntü satırındaki `secret_value` ve `props.id` yüklenmez (değişmez 2); çıktı yok sayılan değer sayısını verir |
| `kb stale` · `kb check` · `kb doctor` · `kb eval` | Bakım; `kb check` tutarlılık sorunlarını ve büyüme raporunu verir (F2: yalnız tutarlılık + `git fsck`; F3: `missing-blob`, `blob-hash-mismatch`). `kb doctor` (`GET /doctor`): git, git-lfs, repo ve LFS `--local` filtresi, veri dizini yalnız sahibine açık (Linux 0700, Windows ACL + kesilmiş miras); her kontrol `ok`/`fail` (+ ipucu) satırı, biri başarısızsa çıkış 1 |
| `kb curator run [--if-needed]` · `kb import-memories` | Küratör |
| `kb tui` · `kb gui` | Arayüzler. `kb tui` TamboUI 0.6.0 (F3; `--no-alt-screen` destekler); `kb gui` F5 |

`kb --version` Maven `project.version`'ını yazar (`kb <sürüm>`).

Çıkış kodları: 0 başarı, 1 hata/bulgu/sunucu reddi ya da hatalı komut satırı, 3 sunucuya ulaşılamıyor.

`-` ile başlayan bir değer (negatif sayı hariç) seçenek sanılır ve komut 1 ile reddedilir; önüne `--` koy:
`kb fact set <id> flags -- -x`. `kb run` komut adından sonrasını zaten komuta verir. `.` ve `..` id olarak reddedilir.

F2'de `kb-client` JVM jar'dır; native-image ve TUI F3'tedir. `kb init` sunucu jar'ında, Neo4j açılmadan çalışır; `revert`,
`sync`, `restore`, `check`, `import-memories`, `run`, `secret` REST üzerinden gider. (ADR-0022).

## 3. TUI (TamboUI)

Neden TamboUI: Ratatui'den esinlenen bir Java TUI kütüphanesi; GraalVM ile anında açılan native binary üretiyor.
Risk: henüz 0.x sürümü. TUI ince bir istemci olduğu için gerekirse Go/Bubble Tea'ye geçmek ucuz.

```
┌ Ara: ornek prod__________________________ [tür: tümü] [ortam: prod] ┐
│ ● ornek-app-01   server    current   2026-05-10                     │
│ ● ornek-db       database  observed  2026-10-29 (scan)              │
│ ○ ders-ornek-tls-yaniltici-test  lesson                             │
├ ornek-app-01 ───────────────────────────────────────────────────────┤
│ Bilgi   hostname  ornek-app-01.ornek.example     user  2026-05-10   │
│         ip @prod  192.0.2.21                      user  2026-05-10   │
│         ip @prod  192.0.2.25  ÇELİŞKİ             agent 2026-10-28   │
│ Secret  deploy-ssh-key @prod · kb:secret/ornek-app-01/prod/deploy-… │
│ İlişki  BEHIND → ornek-lb · RUNS → ornek-proje                       │
└ / ara  ↵ aç  e düzenle  a fact  r ilişki  d arşiv  c çelişki  p öneri  l aktivite  s bayat  q çık ┘
```

| Ekran | Kısayol | İşlev |
|---|---|---|
| Arama + detay | `/`, `↵`, `t` | Yazarken arama (`GET /search`), aramasız gözatma (`GET /entities`), `t` sıradaki tür (şemadan), detay paneli |
| Düzenleme | `e`, `a`, `r` | Form; fact anahtarı ve ilişki türü `GET /schema`'dan seçilir, değeri sunucu doğrular |
| Arşiv | `d`, `u` | Onaylı (varsayılan Vazgeç; `←`/`n` Vazgeç, `→`/`y` Arşivle, `Tab` seçimi değiştirmez); onay açıldığı kaydı arşivler; `u` arşivden çıkarır |
| Çelişkiler | `c`; `n`, `o` | Yan yana güncel \| bekleyen değer, kaynak, tarih; `n` accept-new, `o` keep-old (onaylı) |
| Öneriler | `p`; `y`, `x` | Bütün durumlar, açıklar önce; içerik, kanıt, ret notu; `y` kabul, `x` notlu ret (onaylı) |
| Aktivite | `l`; `f`, `z` | Parti listesi, `f` kaynak/zaman filtresi, partinin değişiklikleri; `z` geri alma (onaylı) |
| Bayat | `s`; `v` | Doğrulanacaklar; `v` "doğruladım": seçili fact'in saklı değeri sunucuda `user` olarak yeniden yazılır (onaylı) |
| Varlık ekle | `+` | Form: tür (şemadan seçilir) ve id → `POST /entities` (`kb add`); boş alan gönderilmez, sunucu eksik alanı adıyla reddeder; ret formda görünür |
| Kapat | `-` | Detayda (`↵`, `↑↓`) en üstteki, ters renkli satırın açık fact'i ya da ilişkisi; onaylı → `POST /facts/{id}/close` / `POST /relations/{id}/close` (`kb fact close`, `kb rel close`); tarihçe kalır. Kapalı satır `closed already`, başka satır `the line is not a fact or a relation` |
| Cypher | `Q` | Salt okunur sorgu formu (son sorguyla açılır) → `POST /cypher` (`kb cypher`); sonuç tablosu `cypher` ekranında (başlık satırı, `truncated` notu), seçili satır sağda sütun sütun; `CypherGuard` reddi (yazma, `secret_value`) formda; palette `reload` sorguyu yeniden koşar |
| Secret'lar | `S` | `GET /secrets` (`kb secret list`): id, placeholder, bu makinede değer var/yok; değer hiçbir yolda istenmez, gösterilmez |
| Dokümanlar | `D`; `i` | `GET /documents` (en yenisi önce, `more` satırı), seçilenin detayı `GET /documents/{id}` (`kb doc list`, `kb doc show`); `i` formu dosya yolu (kb'nin çalıştığı dizine göre), isteğe bağlı ad ve `about` alır ve `kb doc add`'in aynı parçalı yüklemesiyle gönderir; ret formda, sıkıştırılmış dosya uyarısı ileti satırında |
| Bakım | `m`; `1` `2` `3` `4` | `1` tarama (dizin formu → `POST /scan`), `2` sync (onaylı → `POST /sync`), `3` check (`GET /check`), `4` doctor (`GET /doctor`); ayrı bir arka plan iş parçacığında koşar, ekran ve listeler bu sırada çalışmaya devam eder; işler sırayla koşar: önündeki iş bitene kadar satır `waiting…`, çağrısı çıkınca `running…`, sonra `done`/`failed`; çıktı sağda kb'nin yazdığı gibi, ret kırmızı; bekleyen ya da koşan iş ikinci kez gönderilmez (`waiting already`, `running already`); kb tui kapanınca süren çağrı kesilir; bir çağrı en çok kb'nin kendi süresi (5 dk) kadar bekler |
| Sinyaller | `g` | Açık sinyaller ve "Atılanlar" (hiçbir şey üretmeden kapananlar, nedeniyle); yeniden açınca küratör tekrar bakar |
| Yardım, palet, çıkış | `?`, `:`, `q` | Tuşlar ve palet aynı komut tablosundan; ekrana sığmayan yardım `↑↓`/`PgUp PgDn` ile kayar, palet seçili satırı görünür tutar; `Ctrl+C` her yerde çıkar |

TUI dışında kalanlar (CLI'dan): `kb run` (değeri alt sürece verir), `kb hook`, `kb init`, `kb import-memories`,
`kb restore` ve secret değeri (`kb secret set`, `kb secret show`; TUI değeri hiçbir yolda istemez, göstermez).

H8a'da çıkanlar (arama, detay, düzenleme, arşiv; `c p l s` H8b'de, `g` F4'te):

- **Yerleşim:** üstte durum satırı (`agentkb ●`, sunucuya ulaşılamıyorsa `○ unreachable`; `[type: …]`; arama metni), solda
  liste, sağda seçili kaydın detayı (`GET /entities/{id}` JSON), altta ileti satırı ve odağa göre tuş ipuçları. Seçim
  değişince detay kendiliğinden yüklenir; eski cevap atılır.
- **Odak:** liste, arama, detay, form, onay, yardım, palet. Harf kısayolları yalnız liste ve detayda çalışır; aramada,
  formda ve palette harfler metindir (Türkçe harfler dahil); diyalog açıkken bütün tuşlar ona gider. `Esc` kademelidir:
  önce arama metnini temizler, sonra listeye döner.
- **Arama:** `/` ile yazdıkça 150 ms bekleyip `GET /search?limit=20`; yalnız son sorgunun cevabı gösterilir. Boş arama
  gözatmadır (`GET /entities?limit=500`). Seçimin geçip gittiği kaydın detayı istenmez. Yapıştırma bracketed paste ile tek
  olaydır (yapıştırılan `q` ya da satır sonu tuş sayılmaz); metin kontrol ve bidi karakterlerinden arındırılıp tek satır
  olarak yazı alanına girer, listede yok sayılır.
- **Hiçbir şey gizlenmez (değişmez 12):** arşivli ve geçmiş/ham satırlar soluk ve işaretli; kapalı fact `[closed <gün>]`,
  biten ilişki `[ended <gün>]`, `ok` olmayan durum `[conflict]` gibi işaretli. Secret yalnız ad ve placeholder; değer hiç
  istenmez.
- **Formlar:** `Tab` alan değiştirir, `↑↓` şemadaki anahtar/türden seçer (yazılan önekle süzülür; anahtarın tek/çok
  değerli oluşu, biçimi ve izinli değerleri altta yazar), `↵` gönderir, `Esc` vazgeçer. İstemci değeri denetlemez:
  sunucunun reddi (`error; hint`) formda olduğu gibi görünür ve form açık kalır. Kayıt olunca parti ve geri alma komutu
  ileti satırında yazar; sunucunun cevabı yalnız o yazmayı gönderen forma gider. `e` formunda her alias ayrı bir alandır
  (virgüllü alias bölünmez), bir alan yeni alias içindir; boşaltılan alan o alias'ı düşürür. Bir çağrı en çok 10 sn bekler.
- **Komut paleti:** `:` ile açılır, yazdıkça süzer (tam id önce), çalışamayan komut soluk ve nedenli (`no record
  selected`, `archived already`, `not archived`, `the schema is not loaded`); `reload` yalnız palette.
- **İnceleme ekranları (H8b):** `c`, `p`, `l`, `s` ekranı değiştirir ve listesini yeniden ister; `Esc` kayıtlara döner
  (liste yeniden yüklenir), palette `records`. Her ekran solda sunucunun sırasıyla liste (`limit=500`, `more` satırı),
  sağda seçimin detayı; `↵` detaya geçer, orada `↑↓` kaydırır. Kayıt komutları (`/ t e a r d u`) yalnız kayıt
  ekranında, ekran komutları yalnız kendi ekranında çalışır; başka yerde nedenli reddedilir (`only on the records
  screen (Esc)`). Yalnız son istenen listenin ve seçili partinin cevabı gösterilir.
  - **Çelişkiler** (`GET /conflicts`): solda "Current" (sunucunun `current` değerleri; kaynak ve gün kaydın JSON
    görünümündeki aynı anahtar, ortam ve değerli açık fact'ten), sağda "Pending" (değer işaretli, kaynak, gün).
    `n`/`o` → `POST /conflicts/{id}/resolve` `accept-new`/`keep-old` (ADR-0025 karar 11).
  - **Öneriler** (`GET /proposals`): açık/kabul/ret hepsi; gözden geçirilmiş olan soluk ve `[accepted]`/`[rejected]`.
    Detayda içerik, kanıt ve not satır satır, girintili. API eski değeri vermediği için "fark" yok. `y` →
    `POST …/accept`; `x` onay diyaloğunda not alır (harfler, `y`/`n` dahil, nottur; boş not gönderilmez) →
    `POST …/reject` `{note}`. Açık olmayan öneri için `accepted already`/`rejected already`.
  - **Aktivite** (`GET /activity?source=&since=`): satır başına saat, kaynaklar, `+açılan −kapanan ~değişen`,
    kayıtlar; durum satırında `[source: …] [since: …]`. `f` formu filtreyi yazar (boş = hepsi; sunucu denetler, ret
    ileti satırında). Seçili parti `GET /activity/{batch}` ile gelir: değişiklikler, `revertible: z reverts it` ya
    da kırmızı `blocked: the server says this batch cannot be reverted` (sunucu `blockedBy` verdiyse önce geri
    alınacak partilerle; istemci neden çıkarmaz). `z` yalnız
    `revertible` iken soru açar; soru açılan/kapanan/değişen sayısını önceden söyler; sonuç
    `reverted batch <id>: N deleted, M reopened` (+ silinen secret değeri sayısı).
  - **Bayat** (`GET /stale`): sunucunun bayat satırları arama satırı gibi işaretli; sağda kaydın bütün fact'leri,
    son görülme günüyle (`seen <gün>`). `↵` sonra `↑↓` fact seçer; `v` yalnız fact id'sini `POST /facts/{id}/verify`
    ile gönderir, sunucu saklı değeri `user` olarak yeniden yazar (ADR-0022 #22: düşük kaynaklı fact kapanıp aynı
    değerle `user` fact'i açılır, `user`'ınki tazelenir). Ekranda temizlenen değer (bidi, kontrol karakteri) geri
    gönderilmez. Kapalı fact (`a closed fact is history`) ve çelişki
    bekleyen fact (`it waits as a conflict; c resolves it`) doğrulanmaz.
  - **Onay:** her yazma (`n o y x z v`, arşiv gibi) bir sorudan geçer; `Vazgeç` seçili başlar, `←`/`n` Vazgeç,
    `→`/`y` yazma düğmesi (notlu soruda yalnız oklar), `Tab` seçimi değiştirmez, `Esc` vazgeçer. Soru açıldığı
    kaydı yazar; yazmadan sonra parti ve geri alma komutu ileti satırında yazar, ekranın listesi yeniden yüklenir.
- Sunucudan gelen her metin kontrol ve bidi karakterlerinden arındırılmış ve ekranda tek satırdır (satır sonu ve sekme
  boşluk olur; formda gösterilen değer de böyle, gönderilen değer değişmez).

## 4. Masaüstü GUI (`kb-gui`)

Dear ImGui (`imgui-java`), ayrı `kb-gui` modülü; `kb gui` başlatır, `/api/v1` kullanır (ADR-0021). Ekranlar: TUI'nin
bütün ekranları, graf gezgini (ImNodes; komşuluk genişletme, ilişki türü filtresi), salt okunur Cypher konsolu, secret
listesi (sadece adlar), küratör çalışmaları ve eval geçmişi.

GUI secret değerini hiçbir zaman göstermez.
