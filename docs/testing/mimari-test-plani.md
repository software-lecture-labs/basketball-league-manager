# Mimari test planı

Bu plan, [ADR-0001: Katmanlı Monolit Mimari](../adr/0001-katmanli-mimari.md) kararının nasıl doğrulandığını açıklar.
Aşağıdaki kontrollerin hepsi uygulanmıştır ve her derlemede CI'da çalışır (2 Aralık 2026).

## Kontroller

Paket adı, public sınıflara erişimi engellemez. ArchUnit, bytecode üzerinden bağımlılıkları denetler;
yalnızca derlemenin geçmesi mimari uyum kanıtı değildir. [ders notu] ArchUnit kuralları
[ArchitectureTest](../../src/test/java/com/basketballleague/architecture/ArchitectureTest.java)'tedir.

| Kural | Kim korur? | Test |
| --- | --- | --- |
| Resource repository veya entity'ye erişmez; repository yalnızca entity'yi görür; entity ve DTO üst katmanlara bağımlı değildir | ArchUnit | `LAYER_DEPENDENCIES_FOLLOW_ADR_0001` |
| Her sınıf belgelenmiş bir pakettedir | ArchUnit | `EVERY_CLASS_BELONGS_TO_A_DOCUMENTED_PACKAGE` |
| Domain yalnızca JDK kullanır | ArchUnit | `DOMAIN_IS_FRAMEWORK_FREE` |
| `@Transactional` yalnızca service içindedir | ArchUnit | `TRANSACTIONAL_ONLY_IN_SERVICE` |
| Field injection yasaktır | ArchUnit | `NO_FIELD_INJECTION` |
| Entity'de public setter yasaktır | ArchUnit | `ENTITIES_HAVE_NO_PUBLIC_SETTERS` |
| REST entity döndürmez veya kabul etmez | ArchUnit ve resource testleri | Katman kuralı; DTO istek/yanıt sözleşmeleri |
| Maç onayı kısmen kalıcı olamaz; bayat sürümle değişiklik reddedilir | Transaction entegrasyon testi | `GameServiceIT`, `RepositoryIntegrationIT` |
| Puan durumu yalnızca onaylı maçlardan hesaplanır | Birim ve entegrasyon testleri | `StandingsTableTest`, `RepositoryIntegrationIT` |
| Transfer bir bütün olarak tamamlanır | Transaction entegrasyon testi | `TransferServiceIT` |
| Fikstür üretimi bir bütün olarak tamamlanır | Transaction entegrasyon testi | `FixtureServiceIT` |

## Kuralların doğrulanması

ArchUnit kuralı, geçici bir yasak bağımlılıkla başarısız olmalı; ihlal kaldırıldığında yeniden geçmelidir. [ders notu]
Boş sınıf kümesini denetleyen kurallar varsayılan olarak başarısız olur; genel bir sessiz geçiş ayarı açılmamıştır.
Kuralların kırmızı yandığı, ilk ArchUnit PR'ında (#8) kural geçici olarak bozularak gösterildi.

## Transaction doğrulaması

Maç onayında geçersiz durum veya tutarsız skor reddedilmeli; maçın durumu ve hesaplanan puan durumu değişmemelidir.
Aynı maçın iki ayrı kopyasıyla yapılan güncellemelerde `@Version` çakışması doğrulanmalıdır.
`FINISHED` durumundan başlayan onay başarısızsa maç bu durumda kalmalıdır; ayrı puan durumu satırları güncellenmez.
Zaten `CONFIRMED` olan maça tekrar onay isteği reddedilirken mevcut onay ve toplamlar korunmalıdır.

Çok kayıtlı rollback senaryosu transferde sınanır: oyuncunun takımı değiştirildikten sonra transfer kaydının
oluşturulması başarısız olduğunda eski takım korunmalı ve transfer kaydı oluşmamalıdır.

Rollback doğrulamasında gerçek servis transaction sınırı etkin olmalı; hata sonrasındaki kayıtlar yeni bir
persistence context üzerinden okunmalıdır. Elle açılan bir `RESOURCE_LOCAL` transaction yalnızca o testteki
işlem davranışını gösterir; Payara'nın servis üzerindeki `@Transactional` sınırını etkinleştirdiğini kanıtlamaz.

## Puan durumu doğrulaması

- Yalnızca istenen sezondaki `CONFIRMED` maçlar hesaba katılır; diğer durumlar ve sezonlar sonucu etkilemez.
- Oynanan maç, galibiyet, mağlubiyet, atılan ve yenilen sayılar ev/deplasman ve uzatmalı maç örnekleriyle doğrulanır.
- `PointsPolicy` puan hesabı ve eşitlik bozma sırası birim testleriyle sınanır; maçı olmayan takımlar sıfırla görünür.
- İkili averajda yalnızca ilgili takımların birbirleriyle oynadığı onaylanmış maçlar kullanılır.
- Başarılı onaydan sonraki okumada maç bir kez hesaba katılır; tekrar onay reddedilir ve toplamlar değişmez.
- Aynı takımın farklı maçlarının başarılı eşzamanlı onaylarından sonra iki maç da toplamda yer alır.

Sorgu maliyeti temsili sezon verisiyle ölçülür; veri büyüklüğü ve ölçüm sonucu kaydedilir.
Bu ölçüm, sorgu tasarımı ve indeksler değerlendirilmeden ayrı bir özet tabloya geçiş gerekçesi sayılmaz.

## Test seviyeleri ve mevcut CI durumu

Birim testleri iş davranışını, repository entegrasyon testleri migration ve sorguları, ArchUnit yapısal kuralları sınar.
Mockito gerçek JPA/CDI davranışını, ArchUnit hesapların doğruluğunu kanıtlamaz.
Payara üzerinden HTTP kontrolü dağıtımı doğrular; sınır değer testlerinin yerini almaz.

[CI iş akışı] `verify` çalıştırır, birim/ArchUnit testleri ile Testcontainers (`*IT`) entegrasyon testlerini koşar
ve JaCoCo raporunu saklar. Maç onayı (`GameServiceIT`), transfer (`TransferServiceIT`) ve fikstür üretimi
(`FixtureServiceIT`, #28) rollback testleri bu iş akışında çalışır; CI'da atlanmazlar.

[CI iş akışı]: ../../.github/workflows/build.yml
[ders notu]:
  https://github.com/software-lecture-labs/study-notes/blob/d33d07147fb440a76ac89944a5655e2021073da7/java-chapter-09.md
