<div align="center">

# 🏀 Basketball League Manager

**Bir basketbol liginin fikstürünü, maç sonuçlarını ve puan durumunu otomatik yöneten web uygulaması.**
Yönetici veriyi girer, sistem hesaplar, herkes güncel tabloyu görür.

[![Build](https://github.com/software-lecture-labs/basketball-league-manager/actions/workflows/build.yml/badge.svg?branch=dev)](https://github.com/software-lecture-labs/basketball-league-manager/actions/workflows/build.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Jakarta EE 11](https://img.shields.io/badge/Jakarta%20EE-11-blue)
![Payara Micro](https://img.shields.io/badge/Payara%20Micro-7.2026.9-1f6fa8)
![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-336791)

</div>

> [!NOTE]
> Başlangıç verisi olarak gerçek EuroLeague 2025-26 takım ve oyuncu **adları** kullanılır. Skorlar, transferler ve
> istatistikler uygulamada üretilen **demo verisidir**; resmî EuroLeague sonucu değildir. Logo, amblem, fotoğraf ve
> resmî marka görseli kullanılmaz.

### Bir bakışta

| 20 kulüp | 332 oyuncu | 380 maçlık fikstür | 8 tablo | 27 REST uç noktası | 11 mimari kural | 6 ADR |
| :------: | :--------: | :----------------: | :-----: | :----------------: | :-------------: | :---: |

---

## İçindekiler

| Ürün | Teknik | Kullanım |
| --- | --- | --- |
| [Proje kriterleri](#proje-kriterleri-ve-karşılıkları) | [Mimari](#mimari) | [Hızlı başlangıç](#hızlı-başlangıç) |
| [Özellikler](#özellikler) | [Domain modeli](#domain-modeli) | [Kurulum ayrıntıları](#kurulum-ayrıntıları) |
| [Sayfalar](#sayfalar) | [Transaction ve eşzamanlılık](#transaction-ve-eşzamanlılık) | [REST API](#rest-api) |
| [Lig kuralları](#lig-kuralları) | [SOLID](#solid) | [Testler ve kalite](#testler-ve-kalite) |
| [Veri kaynağı](#veri-kaynağı) | [Hata yönetimi ve loglama](#hata-yönetimi-ve-loglama) | [Çalışma düzeni](#çalışma-düzeni) |
| [Ekip](#ekip) | [Mimari kararlar (ADR)](#mimari-karar-kayıtları-adr) | [Teknolojiler](#teknolojiler) |

---

## Proje kriterleri ve karşılıkları

Dersin dönem projesi kriterlerinin her birinin repoda nerede karşılandığı:

| Kriter | Karşılığı |
| --- | --- |
| Mimari seçimi ve gerekçesi, değerlendirilen alternatifler | Katmanlı monolit: [ADR-0001](docs/adr/0001-katmanli-mimari.md) (modüler monolit, hexagonal, vertical slice, mikroservis karşılaştırması) ve [Mimari](#mimari) |
| Kök dizinde README | Bu dosya |
| SOLID ilkeleri | [SOLID](#solid) bölümü, her ilke için koddaki örnekle |
| Statik kod analizi | Yerel SonarQube, [sonuçlar](#statik-analiz-sonarqube) |
| Düzenli commit geçmişi | Küçük PR'lar, maddeli commit gövdeleri, merge commit; [Çalışma düzeni](#çalışma-düzeni) |
| Application Server üzerinde çalışma | Payara Micro 7.2026.9, tek WAR; [Hızlı başlangıç](#hızlı-başlangıç) |
| En az bir veritabanı | PostgreSQL 18, şema Flyway migration'larıyla (V1–V6) |
| En az bir transactional işlem | Maç onayı ve transfer; [Transaction ve eşzamanlılık](#transaction-ve-eşzamanlılık), rollback testleriyle |
| Java | Java 21, Jakarta EE 11 |

---

## Özellikler

İki tür kullanıcı vardır:

- **Lig yöneticisi:** takım ve oyuncu ekler, sezon ve fikstür oluşturur, skor girer ve onaylar, transfer yapar.
- **Ziyaretçi (oyuncu, taraftar):** giriş yapmadan yalnızca görüntüler.

| Özellik | Durum | Açıklama |
| --- | :---: | --- |
| Takım ve oyuncu yönetimi | ✔ | Ekleme ve listeleme. Oyuncu için yalnızca ad, soyad, forma numarası, pozisyon. |
| Otomatik fikstür | ✔ | Çift devreli fikstür (circle method); takım sayısı tek veya çift olabilir. |
| Maç sonucu | ✔ | Çeyrek çeyrek skor (1–4, gerekirse 5+ uzatma) ve oyuncu başına sayı. |
| Maç onayı | ✔ | Skorlar tutarlıysa maç onaylanır ve kilitlenir; onaylı maç puan durumuna girer. |
| Puan durumu | ✔ | Onaylı maçlardan her okumada hesaplanır; ayrı tabloda saklanmaz. |
| Takım sezon özeti | ✔ | Takımın puan durumu satırı ve son beş onaylı maçı. |
| Hafif canlı skor | ✔ | `LIVE` durumu, "CANLI – 3. çeyrek" göstergesi, 5 saniyede bir yenilenen sayfa (WebSocket yok). |
| Transfer | ✔ | Oyuncunun takımı ve forma numarası değişir; transfer geçmişi aynı transaction içinde kaydedilir. |
| İstatistik liderleri | ✔ | Onaylı maçlardan maç başına sayı ortalaması (PPG); tek sorguda ilk 10. |
| Takım ve oyuncu güncelleme | Planlandı | Kayıtlar şimdilik yalnızca eklenir ([#66](https://github.com/software-lecture-labs/basketball-league-manager/issues/66)). |

> [!WARNING]
> Kullanıcı girişi kapsam dışıdır; yönetici sayfaları korumasızdır. Uygulamayı yalnızca yerel demo ortamında
> çalıştırın.

**Kapsam dışı:** EuroLeague'in resmî kuralları, playoff ve Final Four, faul ve ceza takibi, maç simülasyonu,
otomatik veri çekme, logo ve resmî görseller, oyuncuların ek kişisel verileri.

---

## Sayfalar

Sayfalar aynı WAR içinde statik HTML/CSS/JS'tir ve REST API'yi çağırır. Adresler
`http://localhost:8080/basketball-league/` altındadır.

| Sayfa | Adres | İçerik |
| --- | --- | --- |
| Puan durumu | `index.html` | Sezon seçici ve puan tablosu. |
| Canlı skor | `live.html` | Canlı maçlar, çeyrek dökümü, 5 sn otomatik yenileme. |
| Takımlar | `teams.html` | Takım listesi, kadro, sezon özeti ve son beş maç. |
| Fikstür | `fixtures.html` | Haftalara göre maçlar, durum filtresi, maç detayı. |
| Liderler | `leaders.html` | Maç başı sayı ortalamasında ilk 10 oyuncu. |
| Transferler | `transfers.html` | Transfer formu, son transferler, oyuncu geçmişi. |
| Yönetici | `admin/` | Takım, oyuncu, sezon ve fikstür işlemleri; maç sonucu girişi ve onayı. |

Yönetici bölümü herkese açık menüde yer almaz, doğrudan `/admin/` adresinden açılır. Bu bir güvenlik sınırı
değil, düzen ayrımıdır.

---

## Hızlı başlangıç

PostgreSQL 18, JDK 21 ve Payara Micro JAR dosyası kurulu olmalı. Ayrıntılar
[Kurulum ayrıntıları](#kurulum-ayrıntıları) bölümündedir.

```bash
cp .env.example .env                 # DB_URL, DB_USER, DB_PASSWORD değerlerini doldurun
set -a; source .env; set +a          # değişkenleri bu terminale yükleyin
./mvnw flyway:migrate                # şema ve EuroLeague başlangıç verisi
./mvnw clean package                 # target/basketball-league.war
java -jar <payara-micro.jar> --deploy target/basketball-league.war \
     --contextroot /basketball-league --nocluster
scripts/demo-sezon.sh                # (ikinci terminalde) demo sezonu, fikstür, ilk sonuçlar
```

Tarayıcıda `http://localhost:8080/basketball-league/` adresini açın. Windows komutları ayrıntılarda.

---

## Mimari

Uygulama **katmanlı monolit** olarak tasarlandı: tek Maven modülü, tek WAR, tek PostgreSQL veritabanı, tek
uygulama sunucusu. Ekip küçük, iş kuralları tek bir alanda ve bağımsız yayın ihtiyacı yok; bu yüzden katman
sınırları yeterli görüldü ([ADR-0001](docs/adr/0001-katmanli-mimari.md)).

```mermaid
flowchart TB
    browser["🖥️ Tarayıcı<br/>HTML · CSS · JS"]
    subgraph war["Payara Micro · basketball-league.war"]
        direction TB
        resource["<b>resource</b><br/>HTTP ↔ DTO, doğrulama"]
        service["<b>service</b><br/>kullanım senaryosu · @Transactional"]
        repository["<b>repository</b><br/>JPA sorguları"]
        entity["<b>entity</b><br/>durum makineleri, iş davranışları"]
        domain["<b>domain</b><br/>saf kurallar: fikstür, puanlama, eşitlik bozma"]
        dto["<b>dto</b><br/>istek / yanıt record'ları"]
        exception["<b>exception</b><br/>Problem Details eşleyicileri"]
        resource --> service
        resource --> dto
        service --> repository
        service --> entity
        service --> domain
        service --> dto
        repository --> entity
        entity --> domain
        exception -.-> domain
    end
    db[("🐘 PostgreSQL 18")]
    browser -->|REST / JSON| resource
    repository -->|EntityManager| db
```

Oklar izin verilen bağımlılıklardır. Ters yöndeki her erişim (ör. resource'tan repository'ye) mimari testlerde
kırmızı yanar.

| Paket | Sorumluluk | Erişemediği |
| --- | --- | --- |
| `resource` | HTTP isteğini servise, sonucu HTTP yanıtına çevirir. | `repository`, `entity` |
| `service` | Kullanım senaryosu, transaction sınırı, entity ↔ DTO dönüşümü. | `resource` |
| `repository` | `EntityManager` ile yükler, kaydeder, sorgular. | `service`, `resource`, `dto` |
| `entity` | JPA entity'leri; durum değişiklikleri `confirm()`, `transferTo()` gibi metotlarla. | üst katmanlar, `dto` |
| `domain` | Framework'ten bağımsız kurallar, `DomainException` hiyerarşisi. | `jakarta`, `javax`, `java.sql` |
| `dto` | REST sözleşmesi; entity hiçbir zaman REST'ten dönmez. | `entity`, `repository`, `service` |
| `exception` | Hataları Problem Details yanıtına çeviren `ExceptionMapper`'lar. | `domain` ve `dto` dışı |
| `config` | `RestApplication` (`/api`), `DataSourceConfig`, `Clock`; iş kuralı yok. | — |

<details>
<summary><b>Değerlendirilen alternatifler</b> (ADR-0001 özeti)</summary>

| Alternatif | Güçlü olduğu koşul | Bu projede neden seçilmedi? |
| --- | --- | --- |
| Katmansız tek uygulama | Küçük, kısa ömürlü prototip | HTTP, veri erişimi ve iş kuralları iç içe geçer. |
| Modüler monolit | Belirgin iş modülleri | Ayrı modül API'leri şimdilik gerekli görülmedi; ilk yeniden değerlendirme adayı. |
| Hexagonal / Clean | Dış sistemlerden güçlü yalıtım | Ek model ve adaptör düzeni bu kapsamda gerekli görülmedi. |
| Vertical Slice | Özellikleri kendi içinde toplama | Bütün özelliklerde aynı katman sınırları tercih edildi. |
| Mikroservisler | Bağımsız ekip, yayın ve ölçekleme | Maç onayını servislere dağıtmanın tutarlılık maliyeti gerekçelenemedi. |

</details>

<details>
<summary><b>Proje yapısı</b></summary>

```text
basketball-league-manager/
├── docs/
│   ├── adr/                  # Mimari karar kayıtları
│   ├── api.md                # REST API sözleşmesi
│   ├── images/               # README görselleri
│   └── testing/              # Mimari test planı
├── scripts/                  # Demo sezonu betikleri (demo-sezon.sh, demo-sezon.ps1)
├── src/main/java/com/basketballleague/
│   ├── config/               # RestApplication, DataSourceConfig, Clock
│   ├── domain/               # FixtureGenerator, PointsPolicy, TieBreaker, DomainException, record'lar
│   ├── dto/                  # İstek / yanıt record'ları
│   ├── entity/               # Team, Player, Season, Game, Transfer
│   ├── exception/            # ExceptionMapper'lar, Problem Details
│   ├── repository/           # Repository arayüzleri ve JPA implementasyonları (Jpa*)
│   ├── resource/
│   └── service/
├── src/main/resources/
│   ├── META-INF/persistence.xml
│   └── db/migration/         # Flyway migration'ları (V1–V6)
├── src/main/webapp/          # Sayfalar (HTML/CSS/JS)
├── src/test/java/com/basketballleague/
│   ├── architecture/         # ArchUnit kuralları
│   ├── integration/          # Testcontainers PostgreSQL 18 testleri (*IT)
│   └── support/              # Ortak test yardımcıları
├── .env.example              # Yerel ortam değişkenleri şablonu
└── pom.xml
```

</details>

---

## Domain modeli

Sekiz tablo; şema yalnızca Flyway migration'larıyla değişir, uygulama şema üretmez. Puan durumu ve istatistik
liderleri **saklanmaz**, onaylı maçlardan sorguyla hesaplanır ([ADR-0001](docs/adr/0001-katmanli-mimari.md)).

```mermaid
erDiagram
    TEAMS ||--o{ PLAYERS : "kadro"
    TEAMS ||--o{ SEASON_TEAMS : "katılır"
    SEASONS ||--o{ SEASON_TEAMS : "içerir"
    SEASONS ||--o{ GAMES : "fikstür"
    TEAMS ||--o{ GAMES : "ev sahibi / deplasman"
    GAMES ||--o{ GAME_QUARTER_SCORES : "çeyrekler"
    GAMES ||--o{ PLAYER_GAME_STATS : "oyuncu sayıları"
    PLAYERS ||--o{ PLAYER_GAME_STATS : "sayı atar"
    PLAYERS ||--o{ TRANSFERS : "geçmiş"
    TEAMS ||--o{ TRANSFERS : "nereden / nereye"

    TEAMS {
        bigint id PK
        varchar name UK
        varchar city
    }
    PLAYERS {
        bigint id PK
        bigint team_id FK
        varchar first_name
        varchar last_name
        smallint jersey_number "0-99, takım içinde tekil"
        varchar position "PG SG SF PF C"
    }
    SEASONS {
        bigint id PK
        varchar name UK
        date start_date
        varchar status "DRAFT ACTIVE FINISHED"
    }
    SEASON_TEAMS {
        bigint season_id PK, FK
        bigint team_id PK, FK
    }
    GAMES {
        bigint id PK
        bigint season_id FK
        int round_no
        bigint home_team_id FK
        bigint away_team_id FK
        varchar status "SCHEDULED LIVE FINISHED CONFIRMED"
        int home_score
        int away_score
        bigint version "optimistic locking"
    }
    GAME_QUARTER_SCORES {
        bigint game_id PK, FK
        int quarter_no PK "5+ uzatma"
        int home_points
        int away_points
    }
    PLAYER_GAME_STATS {
        bigint game_id PK, FK
        bigint player_id PK, FK
        bigint team_id FK "maç günündeki takım"
        int points
    }
    TRANSFERS {
        bigint id PK
        bigint player_id FK
        bigint from_team_id FK
        bigint to_team_id FK
        smallint new_jersey_number
        timestamptz transferred_at
    }
```

Kurallar veritabanında da korunur: forma numarası `CHECK (0–99)` ve `UNIQUE (team_id, jersey_number)`, bir maçta
iki takım farklı, bir takım aynı turda iki maç oynamaz (`UNIQUE (season_id, round_no, home/away_team_id)`), skor ve
sayılar negatif olamaz. Takım silme `ON DELETE RESTRICT`: maçı veya oyuncusu olan takım yanlışlıkla silinemez.

### Durum makineleri

Durum değişiklikleri setter ile değil, iş dilindeki metotlarla yapılır. Geçerli geçişler enum içinde tanımlıdır;
geçersiz bir geçiş (ör. `SCHEDULED → CONFIRMED`) iş kuralı hatası (409) verir
([ADR-0003](docs/adr/0003-entity-domain-modeli.md)).

<table>
<tr>
<td width="60%">

```mermaid
stateDiagram-v2
    direction LR
    [*] --> SCHEDULED
    SCHEDULED --> LIVE: start
    LIVE --> FINISHED: finish
    FINISHED --> LIVE: reopen
    FINISHED --> CONFIRMED: confirm
    CONFIRMED --> [*]
```

**Maç.** `finish` en az 4 çeyrek ve eşit olmayan skor ister; normal süre eşitse uzatma çeyreği girilir.
`CONFIRMED` maçın skoru kilitlenir ve puan durumuna girer.

</td>
<td width="40%">

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DRAFT
    DRAFT --> ACTIVE: fikstür üret
    ACTIVE --> FINISHED
    FINISHED --> [*]
```

**Sezon.** Takımlar yalnızca `DRAFT` sezona eklenir; fikstür üretilince sezon başlar ve takım listesi sabitlenir.
`ACTIVE → FINISHED` geçişi tanımlı, henüz uç noktası yok.

</td>
</tr>
</table>

---

## Transaction ve eşzamanlılık

Transaction sınırı servis katmanıdır (`@Transactional` yalnızca `service` paketinde; ArchUnit korur). Her
senaryonun geri alma davranışı Testcontainers ile gerçek PostgreSQL üzerinde test edilir.

### Maç onayı

Tek bir `@Transactional` metottur (`GameService.confirm`). İstek, yöneticinin gördüğü maç sürümünü taşır; maç o
arada değiştiyse onay reddedilir ([ADR-0004](docs/adr/0004-mac-onayi-transaction.md)).

```mermaid
sequenceDiagram
    actor Y as Yönetici
    participant R as GameResource
    participant S as GameService
    participant G as Game
    participant DB as PostgreSQL
    Y->>R: POST /games/{id}/confirm (version)
    R->>S: confirm(gameId, version)
    Note over S,DB: Transaction başlar
    S->>DB: Maç, çeyrekler, oyuncu sayıları (tek seferde)
    S->>G: confirm()
    alt Sürüm güncel, maç FINISHED, skorlar tutarlı
        G-->>S: CONFIRMED
        S->>DB: Sürüm artışı ve commit
        R-->>Y: 200 · maç kilitlendi
    else Bayat sürüm, skor uyuşmazlığı veya yanlış durum
        G-->>S: DomainException
        S->>DB: Rollback
        R-->>Y: 409 Problem Details
    end
```

Onay şu tutarlılıkları ister: çeyrek toplamları maç skoruna, her takımın oyuncu sayıları takım skoruna eşit.
Hata verdirilen onaydan sonra maçın hâlâ `FINISHED` kaldığı ve puan durumunun maçı saymadığı
[GameServiceIT](src/test/java/com/basketballleague/integration/GameServiceIT.java)'de test edilir.

### Eşzamanlı skor girişi (optimistic locking)

Maçtaki her değişiklik (başlatma, çeyrek, oyuncu sayısı, bitirme, yeniden açma) `games.version` değerini artırır
ve istemcinin gördüğü sürümle yapılır. İki ekrandan aynı anda girilen skorda kaybolan güncelleme olmaz:

```mermaid
sequenceDiagram
    actor A as Ekran A
    actor B as Ekran B
    participant S as GameService
    participant DB as PostgreSQL
    A->>S: GET maç → version 7
    B->>S: GET maç → version 7
    A->>S: PUT /quarters (version 7)
    S->>DB: kaydet, version 8
    S-->>A: 200 · version 8
    B->>S: PUT /quarters (version 7)
    S-->>B: 409 CONCURRENT_UPDATE
    Note over B: Güncel sürümü yükleyip yeniden girer
```

Çakışma, aynı maçın iki kopyasıyla
[GameServiceIT](src/test/java/com/basketballleague/integration/GameServiceIT.java)
(`staleVersionFromASecondScreenIsRejected`) ve iki ayrı `EntityManager` ile
[RepositoryIntegrationIT](src/test/java/com/basketballleague/integration/RepositoryIntegrationIT.java)'de
test edilir.

### Transfer

`TransferService.transferPlayer` oyuncunun takımını ve forma numarasını değiştirir (`Player.transferTo`) ve
değiştirilemez transfer kaydını oluşturur; ikisi tek transaction'dadır. Kayıt oluşturulamazsa takım değişikliği de
geri alınır ([TransferServiceIT](src/test/java/com/basketballleague/integration/TransferServiceIT.java)).

| Durum | Sonuç |
| --- | --- |
| Hedef takım oyuncunun şu anki takımı | 409 `SAME_TEAM_TRANSFER` |
| Hedef takımda forma numarası dolu | 409 `JERSEY_NUMBER_TAKEN` |
| Oyuncu veya takım yok | 404 |

---

## Lig kuralları

EuroLeague'in resmî kuralları değil, **projenin kendi kuralları** geçerlidir.

### Puanlama ve sıralama

| Sonuç | Puan |
| --- | ---: |
| Galibiyet | 2 |
| Mağlubiyet | 1 |

Basketbolda beraberlik yoktur; normal süre eşit biterse uzatma oynanır. Puanı eşit takımlar şu zincirle ayrılır;
bir adım eşitliği bozamazsa sonrakine geçilir:

```mermaid
flowchart LR
    P["🏆 Puan"] --> H["⚔️ İkili averaj<br/>aralarındaki maçlar"]
    H --> G["➕ Genel averaj<br/>atılan − yenilen"]
    G --> A["🎯 Atılan sayı"]
    A --> N["🔤 Takım adı<br/>A → Z"]
```

Örnek: 10 maçta 8 galibiyet ve 2 mağlubiyet `8 × 2 + 2 × 1 = 18` puan eder. Her halka ayrı bir `TieBreaker`
sınıfıdır; yeni bir kural mevcut kodu değiştirmeden zincire eklenir.

### Fikstür

Circle method (round-robin) ile üretilir ([ADR-0008](docs/adr/0008-fikstur-algoritmasi.md)).

- Her takım diğer her takımla iki kez karşılaşır; ikinci yarıda ev sahibi ve deplasman yer değiştirir.
- Bir takım aynı turda iki maç oynamaz. Takım sayısı tekse her tur bir takım bay geçer.
- Çift sayıda `n` takım için `2(n − 1)` tur ve `n(n − 1)` maç: 20 takımda 38 tur, 380 maç.

<details>
<summary><b>Dört takımlı örnek</b> (ilk yazılan ev sahibi)</summary>

| Tur | 1. maç | 2. maç |
| :-: | :----: | :----: |
| 1 | A – D | C – B |
| 2 | C – A | B – D |
| 3 | A – B | D – C |
| 4 | D – A | B – C |
| 5 | A – C | D – B |
| 6 | B – A | C – D |

</details>

### Maç ve skor kuralları

- Maç 4 × 10 dakika, uzatma 5 dakika (bilgi amaçlı; süre takibi yok).
- Skor ve sayılar negatif olamaz; maç skoru çeyrek toplamına, takım skoru oyuncu sayıları toplamına eşittir.
- Forma numarası takım içinde tekildir (0–99). Pozisyonlar: `PG`, `SG`, `SF`, `PF`, `C`.

---

## REST API

Taban adres `http://localhost:8080/basketball-league/api`. İstek ve yanıt örnekleri, hata kodları ve sınırlar
[docs/api.md](docs/api.md)'dedir. Listeler sayfalıdır (`?page=0&size=20`, en fazla 100).

<details>
<summary><b>27 uç noktanın tamamı</b></summary>

| Alan | Yöntem ve yol | Ne yapar |
| --- | --- | --- |
| Sağlık | `GET /ping` | Uygulama ayakta mı |
| Takımlar | `GET /teams` · `POST /teams` | Listele, ekle |
| | `GET /teams/{id}` | Takım ayrıntısı |
| | `GET /teams/{id}/players` · `POST /teams/{id}/players` | Kadro, oyuncu ekle |
| | `GET /teams/{id}/seasons` | Takımın sezonları |
| | `GET /teams/{id}/seasons/{seasonId}/overview` | Sezon özeti, son beş maç |
| Sezonlar | `GET /seasons` · `POST /seasons` | Listele, oluştur |
| | `GET /seasons/{id}` | Sezon ayrıntısı |
| | `GET /seasons/{id}/teams` · `POST /seasons/{id}/teams` | Sezonun takımları, takım ekle |
| Fikstür | `GET /seasons/{id}/fixtures` · `POST /seasons/{id}/fixtures` | Fikstür, fikstür üret |
| Maçlar | `GET /games/{id}` | Maç, çeyrekler, oyuncu sayıları, sürüm |
| | `POST /games/{id}/start` · `/finish` · `/reopen` · `/confirm` | Durum geçişleri |
| | `PUT /games/{id}/quarters` · `PUT /games/{id}/stats` | Çeyrek skorları, oyuncu sayıları |
| Puan durumu | `GET /seasons/{id}/standings` | Onaylı maçlardan puan tablosu |
| Liderler | `GET /seasons/{id}/leaders?limit=10` | Maç başına sayı ortalamasında ilk N |
| Transferler | `POST /players/{id}/transfers` | Oyuncuyu transfer et |
| | `GET /players/{id}/transfers` · `GET /transfers` | Oyuncunun ve ligin transfer geçmişi |

</details>

```bash
curl http://localhost:8080/basketball-league/api/ping
# {"status":"UP","timestamp":"2026-11-15T10:00:00Z"}
```

---

## Hata yönetimi ve loglama

Hatalar [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) biçiminde (`application/problem+json`)
döner ([ADR-0006](docs/adr/0006-hata-yonetimi-ve-loglama.md)). İstemciye istisna mesajı, SQL hatası, kısıt adı
veya stack trace gönderilmez; ayrıntı yalnızca sunucu logundadır.

| Durum | HTTP | `code` | Log |
| --- | :---: | --- | --- |
| Alan doğrulama hatası | 400 | `VALIDATION_FAILED` + `errors` listesi | DEBUG |
| Bozuk JSON | 400 | `MALFORMED_REQUEST` | DEBUG |
| Kayıt bulunamadı | 404 | kayda özel, ör. `TEAM_NOT_FOUND` | DEBUG |
| Desteklenmeyen yöntem veya içerik türü | 405, 415 | `HTTP_405`, `HTTP_415` | DEBUG |
| İş kuralı ihlali | 409 | kurala özel, ör. `INVALID_FIXTURE_INPUT` | INFO |
| Eşzamanlı güncelleme | 409 | `CONCURRENT_UPDATE` | INFO |
| Veri bütünlüğü ihlali (unique, FK) | 409 | `DATA_CONFLICT` | WARN |
| Beklenmeyen hata | 500 | `INTERNAL_ERROR` | ERROR, stack trace yalnızca burada |

```json
{
    "type": "about:blank",
    "title": "Conflict",
    "status": 409,
    "detail": "Fikstür için birbirinden farklı en az iki takım gerekir.",
    "code": "INVALID_FIXTURE_INPUT"
}
```

İstemci karar verirken `detail` metnine değil kalıcı `code` alanına bakar. Kodların listesi
[`ErrorCode`](src/main/java/com/basketballleague/domain/ErrorCode.java)'da, Türkçe metinler `ProblemCatalog`'dadır.
Loglama SLF4J ve `slf4j-jdk14` ile Payara'nın `java.util.logging` altyapısına yazar.

---

## SOLID

| İlke | Koddaki karşılığı |
| --- | --- |
| **Single Responsibility** | Her katman ayrı iş yapar; her servis tek alan: `TeamService`, `FixtureService`, `GameService`, `StandingService`, `TransferService`. Puan tablosu hesabı veritabanından bağımsız [`StandingsTable`](src/main/java/com/basketballleague/domain/StandingsTable.java)'dadır. |
| **Open/Closed** | Puanlama [`PointsPolicy`](src/main/java/com/basketballleague/domain/PointsPolicy.java) (Strategy; `StandardPointsPolicy` 2/1), eşitlik bozma [`TieBreaker`](src/main/java/com/basketballleague/domain/TieBreaker.java) zinciri. Yeni kural yeni bir sınıftır, mevcut kod değişmez. |
| **Liskov Substitution** | Dört `TieBreaker` aynı karşılaştırma sözleşmesine uyar; `StandingsComparator` hangisi olduğunu bilmeden kullanır ([TieBreakerTest](src/test/java/com/basketballleague/domain/TieBreakerTest.java)). |
| **Interface Segregation** | `PointsPolicy` ve `TieBreaker` tek metotlu arayüzler. Repository arayüzleri yalnızca servislerin kullandığı işlemleri içerir; yalnızca testlerin kullandığı sorgular JPA sınıfında kalır. |
| **Dependency Inversion** | Servisler [`GameRepository`](src/main/java/com/basketballleague/repository/GameRepository.java) gibi repository arayüzlerine bağlı; JPA implementasyonlarını (`JpaGameRepository` …) CDI bağlar, servis kodu JPA'yı tanımaz. Sıralama da somut kurallara değil `TieBreaker` ve `PointsPolicy` soyutlamalarına bağlı. Bağımlılıklar kurucudan gelir, zaman `Clock`'tan okunur (ArchUnit korur). |

---

## Testler ve kalite

| Seviye | Ne test edilir | Araç | Sayı |
| --- | --- | --- | ---: |
| Birim | Domain kuralları, entity durum makineleri, servisler (mock), resource'lar, hata eşleyicileri | JUnit 5, AssertJ, Mockito | 504 |
| Mimari | Katman bağımlılıkları ve kodlama kuralları | ArchUnit | 11 kural |
| Entegrasyon | Migration'lar, kısıtlar, repository sorguları, onay ve transfer rollback'i, sürüm çakışması | Testcontainers (PostgreSQL 18) | 22 |

```bash
./mvnw -B clean verify        # hepsi (Docker gerekir)
./mvnw -B test                # Docker olmadan: birim ve mimari testler
```

`verify`, JaCoCo kapsam raporunu `target/site/jacoco/index.html` dosyasına yazar. CI'da (GitHub Actions)
entegrasyon testleri hiçbir zaman atlanmaz: `main` ve `dev`'e her push'ta ve her PR'da derleme ve bütün testler,
ayrıca CodeQL güvenlik taraması çalışır.

<details>
<summary><b>Mimari kurallar</b> (<a href="src/test/java/com/basketballleague/architecture/ArchitectureTest.java">ArchitectureTest</a>)</summary>

| Kural | Ne korur |
| --- | --- |
| Katman bağımlılıkları | ADR-0001'deki tablo; resource → repository/entity erişimi yasak |
| Belgelenmiş paketler | Her sınıf tablodaki paketlerden birinde |
| Framework'süz domain | `domain` → `jakarta`, `javax`, `java.sql` yasak |
| `@Transactional` yeri | Yalnızca `service` paketinde |
| Alan enjeksiyonu yok | Bağımlılıklar kurucudan |
| Public setter yok | Entity'ler durumunu iş metotlarıyla değiştirir |
| Final olmayan entity alanları | JPA sağlayıcısı alanları nesne oluşturulduktan sonra doldurur |
| Tek hata tabanı | Domain hataları `DomainException`'dan türer |
| Gizli saat yok | `Instant.now()` yerine enjekte edilen `Clock` |
| Standart akış yok | `System.out`, `System.err`, `printStackTrace` yasak |
| Çöplük paket yok | `util`, `common`, `helper`, `misc` paketi açılmaz |

</details>

### Statik analiz (SonarQube)

Yerel SonarQube Community, "Sonar way" kural seti ve kalite kapısıyla. Sunucu adresi ve token komut satırından
verilir, repoya yazılmaz:

```bash
./mvnw -B clean verify sonar:sonar -Dsonar.host.url=http://localhost:9000 -Dsonar.token=<token>
```

Son ölçüm: 3 Aralık 2026, `dev` dalının teslim öncesi son hâli, SonarQube Community 26.11.

| Ölçüm | Sonuç |
| --- | --- |
| Quality Gate | Geçti |
| Güvenilirlik / Güvenlik / Bakım | A / A / A |
| Bug / Açık / Güvenlik noktası | 0 / 0 / 0 |
| Test kapsamı (Java) | %92,4 (yeni kodda %87,1) |
| Tekrarlanan satır | %1,7 (yeni kodda %1,4) |

![SonarQube sonucu: Quality Gate geçti, bütün notlar A, kapsam %92,4](docs/images/sonarqube-v1.0.png)

Arayüz JS'i bug ve kod kokusu için taranır, ama birim testi olmadığından kapsam hesabına girmez; kapsam yalnızca
Java'yı ölçer.

---

## Kurulum ayrıntıları

<details>
<summary><b>1. Gereksinimler ve veritabanı</b></summary>

- JDK 21, PostgreSQL 18, [Payara Micro 7.2026.9](https://www.payara.fish/downloads/) JAR dosyası
- Entegrasyon testleri için Docker (yalnızca `verify`)

`psql` ile yönetici kullanıcısında; şifreyi kendiniz belirleyin, gerçek şifre repoya yazılmaz:

```sql
CREATE USER basketball WITH PASSWORD '<yerel-sifreniz>';
CREATE DATABASE basketball_league OWNER basketball;
```

</details>

<details>
<summary><b>2. Ortam değişkenleri</b></summary>

| Değişken | Örnek |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/basketball_league` |
| `DB_USER` | `basketball` |
| `DB_PASSWORD` | yerel veritabanı şifreniz |

`.env.example` dosyasını `.env` olarak kopyalayıp doldurun; `.env` git tarafından yok sayılır. Payara `.env`
dosyasını kendiliğinden okumaz, değişkenleri Payara'yı başlatacağınız terminale yükleyin.

**macOS / Linux:** `set -a; source .env; set +a`

**Windows (PowerShell):**

```powershell
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    Set-Item "env:$name" $value
}
```

</details>

<details>
<summary><b>3. Şema (Flyway)</b></summary>

Uygulama açılırken migration çalıştırmaz. Değişkenleri yüklediğiniz terminalde:

```bash
./mvnw flyway:migrate         # macOS / Linux
.\mvnw.cmd flyway:migrate     # Windows
```

> [!IMPORTANT]
> `git pull` ile yeni bir migration geldiyse `flyway:migrate` komutunu tekrar çalıştırın. Çalıştırılmazsa yeni
> tabloya dokunan uç noktalar 500 döner. `flyway:info` hangi migration'ların uygulandığını gösterir.

Uygulanmış bir migration asla değiştirilmez; her değişiklik yeni bir `V<sıradaki>__<açıklama>.sql` dosyasıdır.

</details>

<details>
<summary><b>4. Derleme ve Payara Micro</b></summary>

```bash
./mvnw clean package        # macOS / Linux
.\mvnw.cmd clean package    # Windows
java -jar <payara-micro.jar> --deploy target/basketball-league.war --contextroot /basketball-league --nocluster
```

`--nocluster`, gereksiz Hazelcast kümesini ve macOS güvenlik duvarı uyarısını önler.

> [!TIP]
> Ortam değişkeni eksikse veya veritabanına bağlanılamıyorsa uygulama yüklenmez ve `/api/ping` **404** döner.
> Payara'nın konsol çıktısındaki dağıtım hatasına bakın.

</details>

<details>
<summary><b>5. Demo sezonu</b></summary>

Migration'lar şemayı, takımları ve kadroları yükler; sezon, fikstür ve sonuçlar uygulamadan üretilir. Uygulama
çalışırken ikinci bir terminalde:

```bash
scripts/demo-sezon.sh          # macOS / Linux (curl ve jq gerekir)
.\scripts\demo-sezon.ps1       # Windows PowerShell
```

Betik bütün veriyi REST API üzerinden girer:

1. Sezonu oluşturur, takımları ekler ve fikstürü üretir.
2. İlk turların maçlarını başlatır, çeyrek skorlarını ve oyuncu sayılarını girer, bitirir ve onaylar; puan durumu
   ve liderler sayfaları dolar.
3. Sonraki turdan birkaç maçı ilk iki çeyrek girilmiş olarak `LIVE` bırakır; canlı skor sayfası dolar.

| Ayar | macOS / Linux | Windows | Varsayılan |
| --- | --- | --- | :-: |
| Takım sayısı (2–20) | `scripts/demo-sezon.sh 20` | `-TeamCount 20` | 6 |
| Oynanıp onaylanan tur | `PLAYED_ROUNDS=3` | `-PlayedRounds 3` | 2 |
| `LIVE` bırakılan maç | `LIVE_COUNT=1` | `-LiveCount 1` | 2 |

Betik tekrar çalıştırılabilir: var olan sezon ve fikstür korunur, onaylı maçlara dokunulmaz. Sayfaları VS Code
"Go Live" ile değil, Payara üzerinden açın.

> [!NOTE]
> Windows "running scripts is disabled" derse: `powershell -ExecutionPolicy Bypass -File .\scripts\demo-sezon.ps1`

</details>

---

## Teknolojiler

| Teknoloji | Sürüm | Kullanım |
| --- | --- | --- |
| Java (Temurin) | 21 | Programlama dili |
| Jakarta EE Web API | 11.0.0 | JAX-RS, CDI, JPA, JTA, Bean Validation |
| Payara Micro | 7.2026.9 | Uygulama sunucusu |
| PostgreSQL · JDBC sürücüsü | 18 · 42.7.15 | Veritabanı |
| Flyway | 13.13.0 | Şema migration'ları |
| SLF4J + `slf4j-jdk14` | 2.0.20 | Loglama (ADR-0006) |
| JUnit 5 · AssertJ · Mockito | 5.14.4 · 3.27.7 · 5.25.0 | Birim testleri |
| ArchUnit | 1.5.1 | Mimari kuralların testi |
| Testcontainers · EclipseLink | 2.0.5 · 5.0.2 | PostgreSQL 18 entegrasyon testleri |
| JaCoCo | 0.8.16 | Test kapsamı |
| Maven Wrapper | — | Derleme; ayrıca Maven kurmak gerekmez |

---

## Veri kaynağı

Takım ve kadro verisi, kaynak sayfaların sabit sürümlerinden bir kez hazırlanıp Flyway seed migration'larına
yazıldı (`V2__seed_euroleague_2025_26_teams.sql`, `V5__seed_euroleague_2025_26_rosters.sql`). Uygulama veri
çekmez; canlı veri API'si kullanılmaz.

| Bilgi | Değer |
| --- | --- |
| Referans sezonu | EuroLeague 2025-26 (30 Eylül 2025 – 24 Mayıs 2026), normal sezonun 20 kulübü |
| Takım kaynağı | [Wikipedia: 2025–26 EuroLeague](https://en.wikipedia.org/wiki/2025%E2%80%9326_EuroLeague), "Qualified teams" |
| Kadro referans tarihi | 1 Ocak 2026 |
| Kadro kaynağı | Kulüplerin Wikipedia makalelerindeki "Current roster" tablosunun bu tarihten önceki son sürümü; sabit sürüm bağlantıları V5'in başında |
| Alınma tarihi | Takımlar 20 Kasım 2026, kadrolar 25 Kasım 2026 |
| Veri sürümü | `euroleague-2025-26-teams-v1`, `euroleague-2025-26-rosters-v1` |
| Oyuncu alanları | Ad, soyad, forma numarası, pozisyon; 332 oyuncu. Başka kişisel veri yok. |
| Pozisyon eşlemesi | PG, SG, SF, PF, C aynen; "X/Y" için ilk rol; G → SG, F → SF, GF → SF, FC → PF, CG → SG |
| "00" forma numarası | Kaynakta bir oyuncu (Armando Bacot) "00"; sayı sütunu ayıramadığı için 0 |
| Maç sonuçları, transferler | Uygulamada üretilen demo verisi; resmî sonuç değildir |

---

## Mimari karar kayıtları (ADR)

| ADR | Konu | Durum |
| --- | --- | --- |
| [ADR-0001](docs/adr/0001-katmanli-mimari.md) | Katmanlı monolit, EuroLeague veri kapsamı, puan durumunu hesaplama | Kabul edildi |
| [ADR-0002](docs/adr/0002-jakarta-ee-ve-payara-micro.md) | Jakarta EE 11 Web Profile ve Payara Micro | Kabul edildi |
| [ADR-0003](docs/adr/0003-entity-domain-modeli.md) | Entity'ler domain nesnesi, sezon ve maç durum makineleri | Kabul edildi |
| [ADR-0004](docs/adr/0004-mac-onayi-transaction.md) | Maç sonucu, onay transaction'ı ve eşzamanlı değişiklikler | Kabul edildi |
| [ADR-0006](docs/adr/0006-hata-yonetimi-ve-loglama.md) | Hata yönetimi ve loglama politikası | Kabul edildi |
| [ADR-0008](docs/adr/0008-fikstur-algoritmasi.md) | Fikstür üretimi için circle method | Kabul edildi |

0005 ve 0007 numaraları planlama sırasında ayrılmıştı. Eşzamanlılık kararı ADR-0004'te verildi; paket kuralları
ayrı bir belge yerine doğrudan [mimari testlerde](src/test/java/com/basketballleague/architecture/ArchitectureTest.java)
tanımlı. Kuralların nasıl doğrulandığı [mimari test planındadır](docs/testing/mimari-test-plani.md).

---

## Çalışma düzeni

Hafif Gitflow: her iş `dev`'den açılan bir dalda yapılır, PR ile `dev`'e girer, kilometre taşlarında `dev` →
`main` release edilir.

```mermaid
gitGraph
    commit id: "iskelet"
    branch dev
    checkout dev
    commit id: "Flyway V1"
    branch feature
    checkout feature
    commit id: "migration"
    commit id: "servis + test"
    checkout dev
    merge feature id: "PR · merge commit"
    checkout main
    merge dev tag: "v0.1"
    checkout dev
    branch fix
    checkout fix
    commit id: "düzeltme"
    checkout dev
    merge fix
    checkout main
    merge dev tag: "v1.0"
```

- Bir PR tek iş içerir; üretim kodu yaklaşık 400 satırı geçerse bölünür.
- PR'lar CI yeşil olunca ve takım arkadaşı onayından sonra **merge commit** ile birleşir (squash yok);
  birleşen dal silinir.
- Commit mesajı İngilizce tür, Türkçe açıklama ve maddeli gövdeden oluşur:

```text
feat(fixture): çift devreli fikstür üreticisini ekle

- Circle method ile ilk yarıyı, ev/deplasman değişimiyle ikinci yarıyı üretiyor
- Neden: fikstürün elle hazırlanmasını ve tekrar eden eşleşmeleri önlemek
```

---

## Ekip

| Ad | GitHub |
| --- | --- |
| Ömer Ünlü | [@OmerCN1](https://github.com/OmerCN1) |
| Osman Balcı | [@OsmanBlc](https://github.com/OsmanBlc) |
| Mustafa Budak | [@Mustafabdk7](https://github.com/Mustafabdk7) |

Doğuş Üniversitesi, _Java Tabanlı Kurumsal Yazılım Geliştirme_ dersi dönem projesi. Eğitim amaçlıdır; resmî bir
EuroLeague ürünü değildir. EuroLeague adı ve takım adları hak sahiplerine aittir.
