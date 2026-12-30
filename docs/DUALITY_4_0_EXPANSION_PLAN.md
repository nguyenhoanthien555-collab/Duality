# Duality v4.0.0 — Dawn & Equinox Expansion (Master Plan)

**Ngày lập kế hoạch:** 2026-12-31
**Nền tảng hiện tại:** `duality-3.3.0` (commit `5ab7299`, `origin/feat/saber-elements-overhaul`)
- **Kiểm thử hiện tại:** `278` suites / `2,069` tests (`2,050` passed, `19` skipped, `0` failures, `0` errors)
- **Mạng (`ModNetwork`):** Protocol `"19"` (`32` packets) → sẽ nâng lên **`"20"`** trong v4.0.0
- **Loot & Tương thích:** `51` GLMs (`regional_chest_loot` + hard locks `Z=0.004`, `ZX=0.002`), `21` Better Combat `weapon_attributes/*.json`
- **Trạng thái tài liệu:** **CHỈ LẬP PLAN — CHƯA SỬA CODE.**

---

## 0. Tầm Nhìn & Phạm Vi v4.0.0

Bản **v4.0.0 — Dawn & Equinox Expansion** hoàn thiện bản sắc cốt lõi của *Duality* xoay quanh **5 trụ cột** được chốt:

1. **Đối trọng Ánh Sáng (`Celestial Spire` + Boss `Dawn Seraph — Solariel, The Gilded Arbiter`)**: Cân bằng hoàn toàn cặp Quang–Ám với `Warden Depths` + `Warden Dragon`.
2. **Đài Rèn Nhật Thực 3D (`Equinox Forge`)**: Nghi thức chế tạo 3D không gian thế giới kết hợp bệ trưng bày thần khí.
3. **Đá Mài / Khảm Nguyên Tố Đa Mod (`Elemental Imbuing`)**: Mở toàn bộ 9 nguyên tố & 36 phản ứng cho **mọi vũ khí** (vanilla & mọi mod khác).
4. **4 Quái Vật 3D GeckoLib Đặc Trưng (`Elemental Wisp`, `Umbral Stalker`, `Solar Sentinel`, `Astral Acolyte`)**: Làm thế giới sống động theo biome và tạo nguồn farm nguyên liệu/Charm hữu cơ ngoài rương.
5. **Trượng–Lưỡi Hái Nhật Thực (`Equinox Staff-Scythe`)**: 1 thần khí chuyển dạng đúng nghĩa *Duality* giúp khép kín vòng lặp mana cho lối chơi Pháp sư / Spellblade.

> **Không làm loãng mod:** Không thêm vũ khí cận chiến thuần hay relic cộng chỉ số dàn trải ngoài danh sách trên.

---

## 1. Pillar 1 — Đối Trọng Ánh Sáng: `Celestial Spire` & Boss `Dawn Seraph (Solariel, The Gilded Arbiter)`

### 1.1. Tính đối xứng Quang – Ám với `Warden Depths` & `Warden Dragon`

| Hạng mục | Nhánh Ám (đã có — v3.x) | Nhánh Quang (mới — v4.0.0) |
|---|---|---|
| Cấu trúc | `duality:warden_depths` (Deep Dark, `Y <= -20`) | `duality:celestial_spire` (Thành trì nổi trên mây, `Y = 172..220` trên mountain/plains/meadows) |
| Định vị | `Equinox Compass` — **Right-Click** (hoặc Dark/Equilibrium) | `Equinox Compass` — **Shift + Right-Click** (hoặc Light Alignment) — hiện rõ trên actionbar & tooltip |
| Boss cuối | `WardenDragonEntity` (`GODLIKE`, Sculk/Darkness) | `DawnSeraphEntity` (`GODLIKE`, Radiant/Light) |
| Lá chắn Poise | Sonic Shell (khắc chế bởi Solar / kiếm khí / heavy) | **Radiant Aegis** (khắc chế bởi **Eclipse Blade Stage II Lunar**, **Stage III Absolute**, kỹ năng Darkness & đòn nạp nặng) |
| Nguyên liệu đỉnh | `sovereign_echo_heart` | `gilded_armillary_core` |
| Relic / Trophy | `sovereign_resonance_relic` / `warden_dragon_trophy` | `arbiter_halo_relic` / `dawn_seraph_trophy` |

### 1.2. Kiến trúc Cấu trúc `Celestial Spire` (`com.ember.duality.worldgen.spire.*`)
- **Lớp cần thêm:** `CelestialSpireStructure`, `CelestialSpireLayout`, `CelestialSpirePiece`, `CelestialSpireGenerator`, `CelestialSpireData`, `CelestialSpireBossController`.
- **Đăng ký & Data:** Đăng ký trong `ModStructures` và `ModStructurePieces`; bổ sung JSON tại `data/duality/worldgen/structure/celestial_spire.json` và `data/duality/worldgen/structure_set/celestial_spire.json`.
- **Bố cục 4–5 tầng nổi trên mây** (liên kết bằng cầu đá cẩm thạch dát vàng & vòng gió nâng **updraft wind-rings** để người chơi không phải tự xây cột đất mệt mỏi):
  1. **Outer Courtyard:** Sân ngoài canh giữ bởi `Solar Sentinel`.
  2. **Armillary Cloister:** Hành lang thiên cầu chứa `Elemental Wisp`, `Astral Acolyte` và rương phụ.
  3. **Vault of Dawn:** Kho bảo vật (`chests/celestial_spire/{common,rare,boss}`).
  4. **Sanctum of the Arbiter:** Đấu trường trời mở hình tròn (`R = 26b`), lan can vàng thấp, tầm nhìn thông thoáng và **Altar tái đấu**.
- **Định vị song song:** Nâng cấp `WardenDepthsLocatorEvents` (hoặc tách thành `DualityStructureLocatorEvents` dùng chung):
  - **Right-Click** `EQUINOX_COMPASS`: tìm `duality:warden_depths`.
  - **Shift + Right-Click** `EQUINOX_COMPASS`: tìm `duality:celestial_spire`.
- **Tái đấu (Repeatable Rematch):** Tương tác Sanctum Altar khi giữ `SOLAR_ESSENCE`, `DIVINE_CORE` (hoặc `SOLARIEL_CREST`) để triệu hồi lại Solariel sau khi đã đánh bại.

### 1.3. Boss `DawnSeraphEntity` (`duality:dawn_seraph` — *Solariel, The Gilded Arbiter*)
- **Package (`com.ember.duality.dawnseraph.*`, song song cấu trúc `wardendragon`):**
  - Server: `DawnSeraphEntity`, `DawnSeraphBrain`, `DawnSeraphAttack`, `DawnSeraphImpact`, `DawnSeraphBossHandler`.
  - Client/Net: `DawnSeraphRenderer`, `DawnSeraphGeoModel`, `DawnSeraphVfxRenderer`, `SolarielVfxPacket`.
- **Tạo hình 3D (GeckoLib 4):**
  - Thiên sứ thiết giáp vàng cao `~4.2b`, bay lơ lửng tự nhiên.
  - **6 cánh ánh sáng tách khớp** (lớp additive glowmap phủ mỏng `<15%`, không gây mù mắt).
  - **3 vòng thiên cầu armillary xoay ngược chiều** phía sau vầng hào quang, tay cầm **Sunlance** dát vàng.
  - Ngân sách lưới `poly_mesh`: `~8,000–15,000 tris`, chuẩn outward normals.
- **Tích hợp khung Boss & Thành tựu:**
  - Đăng ký `ThreatRegistry` (`GODLIKE`), `1` boss bar native duy nhất (`BossBarRenderer` chặn bar trùng), thưởng **`2,500` XP**.
  - `3` Advancements mới: `enter_celestial_spire`, `slay_spire_sentinel`, `slay_dawn_seraph`.
- **Cơ chế `Radiant Aegis` (Poise Shield):**
  - Giảm sát thương nhận vào khi khiên còn nguyên; **bị phá rất nhanh** bởi **Eclipse Blade Stage II Lunar**, **Stage III Absolute**, kỹ năng/phản ứng **Darkness**, hoặc đòn vận công nặng.
  - Khi `radiantPoise` vỡ: hiệu ứng choáng (`stagger`), âm thanh kim loại thiên cầu rạn vỡ, mở cửa sổ **sát thương `0.62F` shell vulnerability** — tạo lý do chiến thuật thực sự để người chơi chọn rèn nhánh Solar (khắc Warden Dragon) hay Lunar (khắc Solariel).
- **3 Phase chiến đấu (AI áp sát chủ động — rút kinh nghiệm từ Warden Dragon v3.1, không lượn xa câu giờ):**
  - **Phase 1 (100% — Gilded Duelist):**
    - *Sunlance Thrust:* Lao xiên cận/trung có vạch telegraph rõ trước khi đâm.
    - *Seraphim Sweep:* Chém ngang hình lưỡi liềm vàng.
    - *Halo Barrage:* Triệu hồi `6` phi kiếm quang năng lơ lửng khóa mục tiêu trước khi bắn (né hoặc parry được).
  - **Phase 2 (65% — Armillary Judgment):**
    - Triệu hồi **Solar Pylons** (trụ tinh thể có thể phá hủy; nếu bỏ mặc sẽ hồi máu/lá chắn cho Solariel).
    - *Zenith Lance Rain:* Ấn sáng dưới đất telegraph trước khi cột sáng bình minh giáng xuống.
    - Chuyển vị trí trên không ngắn hạn nhưng luôn ưu tiên áp sát người chơi.
  - **Phase 3 (30% — Supernova Arbiter):**
    - Đẩy lùi vòng cánh khi chuyển phase.
    - *Dawn Judgment:* Vòng sóng hoàng kim quét toàn sân có vùng an toàn trong/ngoài được đánh dấu rõ.
    - *Twin Cross-Lance Execution:* Đôi thương chữ thập tốc độ cao.

### 1.4. Phần thưởng Độc quyền & Liên kết `True Eclipse`
- **Rớt đồ độc quyền:** `solariel_feather` (nguyên liệu), `gilded_armillary_core` (lõi boss Ánh Sáng), `arbiter_halo_relic` (đối trọng `sovereign_resonance_relic`), `dawn_seraph_trophy` (Curio trophy + XP/tiện ích).
- **Tổng hợp `True Eclipse`:** Ghép `sovereign_echo_heart` (Warden Dragon / Ám) + `gilded_armillary_core` (Dawn Seraph / Quang) tại **`Equinox Forge`** tạo **`equinox_heart`** — chất xúc tác mở khóa **`Equinox Staff-Scythe` Awakened**, các nâng cấp **True Eclipse Ascension**, và công thức đỉnh cao song cực mà **không phá vỡ** lộ trình Eclipse Blade Stage I–III hiện có.

---

## 2. Pillar 2 — `Equinox Forge` (Đài Rèn Nhật Thực 3D & Bệ Trưng Bày Thần Khí)

### 2.1. Hạ tầng Registry mới (chưa tồn tại ở v3.3.0)
- Thêm `com.ember.duality.registry.ModBlocks` và `com.ember.duality.registry.ModBlockEntities`, đăng ký trong constructor `Duality.java`.
- Khối: `duality:equinox_forge` (`EquinoxForgeBlock`, `BlockEntityType<EquinoxForgeBlockEntity>`, `EquinoxForgeBlockEntityRenderer`, `BlockItem` trong `ModCreativeTab`).

### 2.2. Thiết kế 3D & Tương tác Không-GUI (World-Space Ritual)
- **Model bệ rèn:** Bệ bát giác obsidian phối đá cẩm thạch dát vàng (`1.0 × 1.0 × 1.15b`), viền khảm vòng ấn Nhật–Nguyệt, hiển thị vòng astrolabe xoay mờ phía trên khi có đồ.
- **Tương tác trực tiếp bằng tay (kèm phản hồi Actionbar / Jade-WAILA rõ ràng):**
  1. **Right-Click giữa bệ bằng vũ khí / catalyst:** Đặt món đồ lơ lửng và xoay nhẹ tại `y + 0.65b` (render đầy đủ model 3D, kể cả `GeoItem` như Eclipse Blade, Primordial Tridents, Secret Sabers, Staff-Scythe).
  2. **Right-Click thêm tối đa `4` nguyên liệu phụ:** Các nguyên liệu xếp vòng và bay quanh món chính ở bán kính `orbitRadius = 0.72b`.
  3. **Right-Click tay không (hoặc Shift + RMB với chất xúc tác)** khi khớp công thức: Kích hoạt **Nghi Thức Rèn `3.5s`**:
     - Vòng nguyên liệu xoáy tụ vào tâm và tăng tốc.
     - Đôi tia sáng **Vàng (Solar) + Tím (Lunar)** từ trên cao hội tụ xuống bệ.
     - Âm thanh búa/chuông thiên cầu dâng cao đến đỉnh (`equinox_forge_complete.ogg`), bùng nổ sóng chấn động nhẹ rồi xuất hiện thành phẩm lơ lửng trên bệ.
     - **Bảo toàn 100% NBT** quan trọng: enchantments, custom name, damage, repair cost, imbue tags, forge stage.
- **Chế độ trưng bày (3D Display Pedestal):** Đặt bất kỳ vũ khí nào lên bệ mà không kích hoạt rèn sẽ biến đài thành giá trưng bày 3D cho căn cứ (LOD cull trên client quá `32b`, `0` tick spam).

### 2.3. Hệ công thức `duality:equinox_forge` & JEI
- Định nghĩa `EquinoxForgeRecipe` (`isSpecial() == false`, kèm hỗ trợ hiển thị JEI qua plugin tùy chọn hoặc fallback recipe sạch).
- Phạm vi công thức hỗ trợ:
  - Lộ trình uy tín cho **Eclipse Blade** Stage I → II Solar / II Lunar → III Absolute (tùy chọn song song hoặc đồng bộ sạch, tránh softlock).
  - **Awakened Primordial Tridents**, **`The Call of God`**.
  - Rèn & nâng cấp **`Equinox Staff-Scythe`**.
  - Tổng hợp **`equinox_heart`**.
  - **Khảm Đá Nguyên Tố cố định** (Pillar 3).

---

## 3. Pillar 3 (Nhóm 2A) — `Elemental Imbuing` (Đá Mài / Dầu Nguyên Tố Cho Mọi Vũ Khí)

### 3.1. Mục tiêu
Cho phép người chơi kích hoạt đầy đủ **9 nguyên tố & 36 phản ứng** của Duality bằng **BẤT KỲ** vũ khí cận chiến, cung, nỏ nào — kể cả vũ khí từ mod khác (Cataclysm, Better Combat, Tinkers, Silent Gear, Cisco's RPG...) **mà không cần hardcoded dependency**.

### 3.2. Hai bậc khảm bổ trợ nhau

| Bậc | Vật phẩm | Cách dùng | Thời lượng / Sức mạnh | NBT Keys |
|---|---|---|---|---|
| **Tạm thời** (Early–Mid) | `9` **Elemental Oils / Whetstones** (`fire_oil` ... `darkness_oil`, chế tạo rẻ từ Essence/Charm shard + Honeycomb/Blaze/Amethyst) | Cầm Oil tay phụ + vũ khí tay chính rồi Right-Click (hoặc công thức ghép nhanh) | **`180s` (3 phút) / `60` đòn**, gắn gauge **`+18–25`**, ICD **`15t`/mục tiêu** | `duality_imbue_temp_el`, `duality_imbue_temp_hits`, `duality_imbue_temp_expiry` |
| **Cố định** (Mid–End) | `9` **Elemental Runestones** (Superior/Greater Essence + Prismatic Gem) + `Purifying Whetstone` (gỡ bỏ) | Khảm tại **`Equinox Forge`** lên vũ khí không có nguyên tố gốc | Vĩnh viễn (đổi được bất kỳ lúc nào), gắn gauge **`+30`**, ICD **`12t`/mục tiêu**, không cộng sát thương phẳng gây lạm phát | `duality_imbue_perm_el` |

### 3.3. Hook Tương thích Đa Mod (`com.ember.duality.imbue.ElementalImbueEvents`)
- **`LivingHurtEvent` (`LOW` priority):** Chặn `!event.isCanceled()`, kiểm tra `DualityDamageTypes.isSynthetic()` và cờ chống đệ quy `IN_IMBUE` (`ThreadLocal` với `try/finally remove()`). Nếu vũ khí có nguyên tố bẩm sinh (ví dụ Primordial Trident), ưu tiên nguyên tố gốc.
- **Cung / Nỏ (`EntityJoinLevelEvent` + `ProjectileImpactEvent`):** Gắn tag nguyên tố lên `AbstractArrow` ngay lúc bắn ra từ cung/nỏ đã imbue, kích hoạt phản ứng đúng vị trí tên cắm trúng.
- **Tooltip (`ItemTooltipEvent`):** Hiện dòng màu gọn gàng cho thời gian/số hit còn lại (Oil) hoặc huy hiệu cố định `§6Imbued: [Element]` + gợi ý phản ứng nổi bật (Runestone).

---

## 4. Pillar 4 (Nhóm 2B) — 4 Loài Quái Vật 3D GeckoLib Đặc Trưng

Package mới: `com.ember.duality.entity.mob.*`, đăng ký đồng bộ tại `ModEntities`, `ModEntityAttributes`, `SpawnPlacements`, Forge `biome_modifier` JSON, Living Codex Bestiary (có 3D preview), và spawn egg trong `ModCreativeTab`.

| Entity ID | Hình dáng 3D | Biome / Điều kiện spawn | Hành vi chiến đấu | Drop chính |
|---|---|---|---|---|
| `duality:elemental_wisp` (`7` biến thể: Fire, Water, Ice, Lightning, Earth, Nature, Wind) | Tinh linh pha lê/lồng đèn nổi (`0.7×0.9b`) có mảnh nguyên tố xoay quanh | Theo biome/thời tiết (Sa mạc/Nether → Fire, Biển/Sông → Water, Tuyết → Ice, Bão/Đỉnh núi → Lightning, Hang/Badlands → Earth, Rừng/Lush → Nature, Núi gió/Trời → Wind) | Bay nhẹ, trung lập đến nhút nhát ban ngày; khi bị khiêu khích bắn cầu nguyên tố telegraph (`SkillProjectile`) | `Elemental Essence` / shard đúng hệ + **`6%` Basic Element Charm** đúng hệ (nguồn farm ngoài rương) |
| `duality:umbral_stalker` | Sát thủ sừng bóng đêm (`0.8×2.1b`), tua tối mềm và visor tím phát sáng | Hang sâu (`Y < 0`), Rừng tối ban đêm, sảnh ngoài `Warden Depths` | Tiếp cận tàng hình ngắn (lộ mắt sáng + tiếng thì thầm), lướt chém blink-slash, yếu trước sát thương Quang | `dark_piece`, `void_shard`, `shadow_fragment` (hiếm) |
| `duality:solar_sentinel` | Hộ vệ cẩm thạch–vàng lơ lửng (`1.1×2.4b`), cầm khiên tháp mặt trời & kích ánh sáng | Đỉnh núi / phế tích nắng ban ngày & sân ngoài `Celestial Spire` | Giương Radiant Shield trước mặt (phản tên phía trước; vỡ khi đánh sườn/đòn nặng/Darkness), quét kích hình vòng cung | `light_piece`, `solar_essence`, `holy_emblem` (hiếm) |
| `duality:astral_acolyte` | Tu sĩ áo choàng vàng bay (`0.7×2.0b`) có vòng cầu nguyện xoay quanh | Hành lang trong `Celestial Spire` | Tụ tia sáng vàng có telegraph hoặc buff khiên tạm cho `Solar Sentinel` gần bên (ngắt chiêu được bằng đòn cận chiến) | `lunar_dust`, `radiant_crystal`, `celestial_string`, mảnh/cuộn `solar_sigil` hiếm |

- **Kiểm soát hiệu năng & Mob Rarity:**
  - Giới hạn chặt spawn weight qua `DualityConfig` (`customMobSpawnMultiplier`, toggle bật/tắt từng nhóm).
  - Tích hợp `MobRarityEvents`: `Elemental Wisp` **không** roll lên `GODLIKE`; `Umbral Stalker` & `Solar Sentinel` tối đa `LEGENDARY`.

---

## 5. Pillar 5 (#7) — `Equinox Staff-Scythe` (Trượng–Lưỡi Hái Nhật Thực)

### 5.1. Vai trò & Cách sở hữu
- Là **1 vũ khí chuyển dạng duy nhất** hoàn thiện lối chơi Pháp sư / Spellblade (Charm / Sigil / Ritual) mà không làm loãng kho kiếm cận chiến.
- **Lộ trình sở hữu (2 bậc, tại `Equinox Forge`):**
  - **Bản thường (Mid–Late):** Rèn từ `celestial_ingot` + `abyssal_ingot` + `artifact_core` tại `Equinox Forge`.
  - **Bản Awakened (Endgame):** Nâng cấp bằng **`equinox_heart`** (hợp nhất chiến lợi phẩm Warden Dragon + Dawn Seraph).

### 5.2. Mô hình 3D GeckoLib & Biến hình (`com.ember.duality.staffscythe.*`)
- Item ID: `duality:equinox_staff_scythe` (`GeoItem`), lưu trạng thái trong NBT (`DualityForm`: `"staff"` | `"scythe"`), item property predicate `duality:form`.
- Animation clips: `idle_staff`, `idle_scythe`, `transform_to_scythe`, `transform_to_staff`, `cast_pulse`.
  - **Dạng Trượng (Quang / Solar):** Quả cầu mặt trời pha lê nằm gọn trong đầu trượng bán nguyệt dựng đứng.
  - **Dạng Lưỡi Hái (Ám / Lunar):** Quả cầu tách thành lõi nhật thực đen, lưỡi hái năng lượng tím–bạc sắc lẹm bung ra vuông góc `90°` từ đầu trượng.
- Kèm file tương thích Better Combat: `data/duality/weapon_attributes/equinox_staff_scythe.json`.

### 5.3. Cơ chế Song Dạng (`Shift + RMB` đổi dạng, CD `12t`)

| Dạng | Nội tại / Đòn đánh | Chỉ số & Hồi Mana |
|---|---|---|
| **Trượng (Quang — Caster)** | Nội tại cầm tay chính (nối vào `PlayerSkillController` & `ElementSkillCastManager`) | **`-22%` mana cost** (`-28%` Awakened) cho Charm/Sigil/Ritual, **`+15%` cast speed** cho Sigil/Ritual |
| **Trượng — RMB (*Astral Bolt*)** | CD `14t`, tốn `0` mana | Bắn tia sáng vàng–trắng (`18b`, `6.5` magic dmg, gắn gauge Light hoặc Charm hiện hành nửa lực), **hồi `+8` mana** khi trúng |
| **Trượng — LMB** | Đánh gậy nhẹ (`5.5 AD / 1.5 SPD`) | **Hồi `+5` mana** khi trúng |
| **Lưỡi Hái (Ám — Reap) — LMB** | `9.5 AD / 1.45 SPD` (Awakened `11.5 AD`), quét `135° / 4.0b` | Hút **`+16` mana** từ mục tiêu chính (`+6`/mục tiêu phụ, tối đa **`+32`/nhát**, ICD `8t`, lọc qua `EclipseBladeItem.isDetonatableTarget` để chống farm trên armor stand/đồng minh) |
| **Lưỡi Hái — RMB (*Eclipse Reap*)** | CD `90t`, tốn `0` mana | Chém đôi lưỡi liềm tối–vàng (`5.5b`, `160°`, `1.8× AD` magic-edged), **kéo nhẹ quái tụ lại** (dọn combo Sigil/Ritual), gây `Weakness` ngắn, hút **`+35` mana** (**`+50`** nếu trúng `3+` quái) |

- **Nội tại cộng hưởng (*Equinox Flow*):** Đổi từ **Lưỡi Hái → Trượng** ngay sau khi hút đủ `>= 40` mana sẽ nhận buff **`Harmonic Surge` (`5s`)**: tăng **`+15%` sức mạnh** cho lần cast Sigil/Ritual kế tiếp kèm vòng sáng vàng–tím quanh nhân vật.
  - Vòng lặp chiến đấu mẫu: *`Lưỡi Hái Eclipse Reap` (gom quái + hút 50 mana) → `Shift+RMB` (kích Harmonic Surge) → `Trượng cast Ritual` (rẻ mana hơn, nhanh hơn, mạnh hơn) → `Shift+RMB` → `Lưỡi Hái` hút lại!*

---

## 6. Hệ Thống Liên Thông (Cross-Cutting)

- **Mạng (`ModNetwork`, Protocol `"19" → "20"`):**
  - `SolarielVfxPacket` (đòn đánh, pylon, phase, Radiant Aegis shatter của Dawn Seraph).
  - `EquinoxForgeVfxPacket` (nghi thức rèn `3.5s`, tia vàng–tím, hoàn tất).
  - `StaffScytheVfxPacket` (Astral Bolt, Eclipse Reap, Harmonic Surge, âm/vfx đổi dạng).
- **Âm thanh (`ModSounds`, `sounds.json`, `tools/audio/generate_v4_sfx.py`):**
  - Tổng hợp mono `44.1 kHz` Ogg Vorbis (đỉnh `< -0.3 dBFS`, không clipping): SFX Solariel & Celestial Spire, chuông/búa nghi thức Equinox Forge, bôi dầu nguyên tố, tiếng cánh/giọng 4 quái 3D, và cơ chế biến hình + gặt mana của Staff-Scythe.
- **Asset 3D & Texture Pipeline:**
  - Script Python sinh mesh GeckoLib, atlas `512×512`, glowmap `<15%` diện tích (không chói), icon `32×32` HD.
  - Render kiểm tra headless trước khi vào game thật kiểm chứng.
- **Codex, Patchouli, Advancements, Loot & Config:**
  - Thêm mục cấu hình v4.0 trong `DualityConfig`: `celestialSpireEnabled`, `customMobSpawnMultiplier`, `imbueEnabled`.
  - Cập nhật Living Codex (Bestiary + 3D previews cho Boss & 4 quái mới + Weapons cho Staff-Scythe), Patchouli `v4.0.0`, Advancements mới, và `loot_tables/chests/celestial_spire/{common,rare,boss}.json`.

---

## 7. Checklist Chống Hồi Quy (Anti-Regression)

- Giữ xanh toàn bộ **`2,069`** bài JUnit test hiện có (không phá contract cũ).
- **Tuyệt đối không** chỉnh sửa `warden_dragon.animation.json` (ràng buộc byte-identity / SHA-256).
- Giữ nguyên `51` GLM hiện có và mọi hard lock (`Z=0.004`, `ZX=0.002`, `eclipse_fragment_end_city=0.02`, `element_charms_structure_chests=0.075`, `trident_*=0.012`, `sigil_*=0.006`).
- Không gọi `Minecraft.getInstance()` ở code server / dedicated-server-safe (`DataTickets` / bridge pattern).
- Mọi renderer VFX client dùng `ConcurrentHashMap` / `CopyOnWriteArrayList` và gọi `clear()` khi logout / đổi chiều trong `RendererManager`.
- Mọi phép trừ/đánh phụ dùng `DualityDamageTypes.through` + cờ chống đệ quy + lọc đồng minh an toàn.

---

## 8. Lộ Trình Triển Khai 5 Phase

| Phase | Nội dung chính | Cổng kiểm chứng (Gate) |
|---|---|---|
| **Phase 1** | Nền tảng `ModBlocks`, `ModBlockEntities`, `ModNetwork` v20 + **Pillar 2 (`Equinox Forge`)** + **Pillar 3 (`Elemental Imbuing`)** | Test recipe NBT preservation, imbue trên kiếm vanilla/mock modded & cung, không lỗi ded-server, compile + JUnit xanh |
| **Phase 2** | **Pillar 5 (`Equinox Staff-Scythe`)** + hook giảm mana / tăng cast speed vào `PlayerSkillController` & `ElementSkillCastManager` | Test công thức `Equinox Forge`, chuyển dạng, hút mana có cap/ICD, *Equinox Flow*, kiểm tra 1P/3P & Better Combat JSON |
| **Phase 3** | **Pillar 4 (`4` quái GeckoLib 3D)** + biome modifiers + Codex Bestiary & 3D preview | Kiểm tra outward normals, glowmap, spawn weight, bảng drop Charm/Essence, Mob Rarity caps |
| **Phase 4** | **Pillar 1 (`Celestial Spire` + `Dawn Seraph Solariel`)** + `Equinox Compass` định vị kép + `equinox_heart` & phần thưởng | Kiểm tra arena `R=26b`, updraft, AI áp sát 3 phase, `Radiant Aegis` khắc chế bởi Lunar/Darkness, rematch altar |
| **Phase 5** | Mastering toàn bộ SFX v4.0, đồng bộ Codex / Patchouli / Advancements / Better Combat / Docs, build **`duality-4.0.0.jar`** | Full JUnit suite + kiểm tra JAR sạch + kiểm chứng live trong game (`TPS ~20.0`, 25-mob stress test, `0` lỗi log) |
