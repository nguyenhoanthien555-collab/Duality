# Duality v3.1.0 — Kế Hoạch Chi Tiết: Eclipse Blade (Kiếm Khí Vận Công 3 Tầng), Forge/JEI Rõ Ràng & Đại Tu AI + Cân Bằng Warden Dragon

> **Phiên bản mục tiêu:** `3.1.0` (phát triển trên nền `v3.0.0`, commit `1c566c4`)  
> **Trạng thái:** **CHỈ LẬP KẾ HOẠCH — Chưa chỉnh sửa mã nguồn hay tài nguyên**  
> **Ngày lập:** `2026-12-30`  
> **Nguyên tắc xuyên suốt:** Mọi thông số, điều khiển, thực thể, shader, công thức và hành vi AI đều bám đúng code hiện tại của repo `forge-1.20.1-47.4.22-mdk` để khi triển khai không xảy ra lệch hợp đồng hay sinh lỗi hồi quy.

---

## Tổng Quan 4 Trụ Cột

| Trụ cột | Tên hạng mục | Mục tiêu chính | Các file trọng tâm |
| :--- | :--- | :--- | :--- |
| **Pillar 1** | **Eclipse Blade — Lối Chơi 2 Nút & Kiếm Khí Bay Thực 3 Tầng** | Bỏ hoàn toàn Parry/Dash phụ; chỉ giữ LMB (combo tích stack) + Giữ RMB (vận công trực tiếp từ 0→3 stack, thả phóng đường kiếm khí ngang bay thực). Tầng 3 là duy nhất xuyên tường và không giảm sát thương theo khoảng cách. | `EclipseMartialState.java`, `EclipseBladeItem.java`, `EclipseBladeEvents.java`, **`EclipseSwordQiEntity.java` (mới)**, **`EclipseSwordQiRenderer.java` (mới)**, `ModEntities.java` |
| **Pillar 2** | **Cảm Giác Vận Công Đơn Giản & Bản Sắc 3 Giai Đoạn Rèn** | Giữ cảm giác nạp khí 3 nấc gọn nhẹ (tư thế 1P + 3 hạt HUD + 3 nấc âm thanh) và bản sắc rõ nét cho Stage I / II Solar / II Lunar / III Absolute (kèm Song Ảnh Tầng 3). | `EclipseBladeItemRenderer.java`, `EclipseBladeHudOverlay.java`, `EclipseMartialVfxRenderer.java`, `ModSounds.java` |
| **Pillar 3** | **Hệ Thống Forge & JEI Rõ Ràng + Dọn Tooltip** | Thay thế `duality:legendary_upgrade` (`CustomRecipe` bị JEI ẩn) bằng `duality:legendary_forge` (`isSpecial() = false`) với JSON tường minh, thêm biến thể Stage vào Creative Tab, và xóa hướng dẫn công thức khỏi tooltip Eclipse Blade (chỉ ghi tầng hiện tại). | **`LegendaryForgeRecipe.java` (mới)**, `ModRecipeSerializers.java`, `ModCreativeTab.java`, `data/duality/recipes/*.json`, `EclipseBladeItem.java`, `en_us.json` |
| **Pillar 4** | **Đại Tu Toàn Bộ AI & Buff Cân Bằng Warden Dragon** | Xóa hoàn toàn vòng lặp orbit/standoff gây xoay vòng vòng; chuyển sang AI áp sát trực diện + đón đầu (Lead Intercept) + Single Yaw Authority + 3 chế độ (Cận chiến / Áp sát / Trừng phạt bỏ chạy). Buff boss mạnh hơn nhưng cân bằng. | `WardenDragonAttackGoal.java`, `WardenDragonBrain.java`, `WardenDragonAttack.java`, `WardenDragonBossPhase.java`, `WardenDragonEntity.java`, `WardenDragonPoise.java` |

---

## Pillar 1 — Eclipse Blade: Điều Khiển 2 Nút & Cơ Chế Vận Công Kiếm Khí 3 Tầng

### 1.1. Tối giản 100% về đúng 2 nút (xóa cơ chế thừa)

Loại bỏ hoàn toàn khỏi `EclipseBladeItem`, `EclipseBladeEvents`, `EclipseMartialState` và `EclipseMartialData`:
- **Xóa** `Hóa Kình` Parry (`openSoftParry`, `tryOpenParry`, `isParryActive`, `onParrySuccess`, `PARRY_TAP_MAX_TICKS`, `PARRY_WINDOW_TICKS`, `PARRY_COOLDOWN_TICKS`).
- **Xóa** `Phản Kiếm` Riposte (`consumeRiposte`, `isRiposteActive`, `RIPOSTE_WINDOW_TICKS`, `RIPOSTE_DAMAGE_MULT`).
- **Xóa** `Shift + Right-Click` Stance Swap Dash (`performStanceSwapDash`, `tryStanceSwapDash`, `isDashIFramesActive`, `DASH_*`) và `Hòa Khí` Harmony (`harmonyUntilTick`, `HARMONY_*`).
- **Xóa** `Perfect Timing` window (`PERFECT_WINDOW_START/END`, `isPerfectTiming`, `isPerfectPinged`) — không ép người chơi canh khung nhỏ 5 tick khi thả.
- **Xóa** kiểu nổ Burst AOE vòng tròn tại chỗ & `PendingSheathePop` (`KIND_SHEATHE_SLASH`, `executePendingSheathePop`, `sendBurstPacket` trong luồng giữ RMB).
- Giữ lại **`IN_MARTIAL_SKILL` `ThreadLocal` guard** (fix từ audit `v3.0.0`) và `isDetonatableTarget` (hỗ trợ cả mob thường/trung lập/boss) để đảm bảo an toàn tuyệt đối chống đệ quy `StackOverflowError`.
- Giữ lại optional **Relic Resonance** (`The Call of God`): bonus gọn nhẹ (`+15%` tốc độ tích `Qi` từ LMB, `Corrupted Edge` `-10%` Holy / `+50%` Unholy, `Soul Harvest`, `Eclipse Presence`) — không bao giờ là điều kiện bắt buộc để dùng thanh kiếm.

Chỉ còn **đúng 2 thao tác điều khiển**:
1. **Chuột trái (`LMB` — Combo 4 nhát cận chiến):**
   - Chuỗi `Khởi → Thừa → Chuyển → Hợp`, cửa sổ nối combo `24 ticks` (`1.2s`).
   - Hệ số sát thương: `1.00× / 1.10× / 1.22× / 1.45×`.
   - Tích Nội Công (`Qi`, phạm vi `0..300`, mỗi `100 Qi = 1 Stack`, tối đa `3 Stack`):
     - Nhát 1: **`+20 Qi`**
     - Nhát 2: **`+24 Qi`**
     - Nhát 3: **`+26 Qi`**
     - Nhát 4: **`+30 Qi`**
     - **Tổng 1 vòng combo 4 nhát = `+100 Qi` = đúng tròn `1 Stack`**.
   - Ngoài giao tranh: sau `160 ticks` (`8.0s`) không đánh/vận công, giảm nhẹ `-25 Qi` mỗi `60 ticks` (`3.0s`) để HUD tự ẩn sạch khi cất khỏi combat.
2. **Giữ chuột phải (`Hold RMB` — Vận Công & Thả Phóng Kiếm Khí):**
   - **Tự vận công trực tiếp từ `0 Stack`:** KHÔNG bắt buộc phải đánh chuột trái trước. Người chơi giữ chuột phải từ `0 Stack` sẽ tự tụ Nội Công liên tục từ `0 → 1 → 2 → 3 Stack`, thả ra là chém phóng kiếm khí luôn.
   - **Hưởng lợi từ Stack đã tích sẵn bằng Chuột trái (Hybrid Charge Timing):**
     - Với mỗi tầng `t ∈ {1, 2, 3}`:
       - Nếu người chơi **đã có sẵn** Stack ở tầng `t` (từ LMB): chỉ cần **`6 ticks` (`0.30s`)** để nạp mở khóa tầng `t`.
       - Nếu người chơi **chưa có** Stack ở tầng `t` (tự vận công): cần **`12 ticks` (`0.60s`)** để tụ đầy `+1 Stack` cho tầng `t`.
     - **Bảng mốc thời gian đạt từng tầng (tính theo số Stack có sẵn lúc bấm giữ RMB):**

       | Stack ban đầu (từ LMB) | Mở khóa Tầng 1 | Mở khóa Tầng 2 | Mở khóa Tầng 3 (Full) | Thả quá sớm (không tốn stack, không CD) |
       | :---: | :---: | :---: | :---: | :---: |
       | **0 Stack** | `12t` (`0.60s`) | `24t` (`1.20s`) | `36t` (`1.80s`) | `< 12t` |
       | **1 Stack** | `6t` (`0.30s`) | `18t` (`0.90s`) | `30t` (`1.50s`) | `< 6t` |
       | **2 Stack** | `6t` (`0.30s`) | `12t` (`0.60s`) | `24t` (`1.20s`) | `< 6t` |
       | **3 Stack** | `6t` (`0.30s`) | `12t` (`0.60s`) | `18t` (`0.90s`) | `< 6t` |

   - **Cơ chế tiêu hao Stack & Hồi chiêu:**
     - Thả chuột phải ở Tầng `k` (`k ∈ {1, 2, 3}`) → tiêu hao **đúng `k` Stack (`k × 100 Qi`)**.
     - Ví dụ: đang có `3 Stack` mà thả sớm ở Tầng 1 → chỉ tốn `1 Stack` (còn giữ lại `2 Stack`) và chỉ chịu hồi chiêu ngắn của Tầng 1.
     - Nếu tự vận công từ `0 Stack` lên tới Tầng 3 rồi thả → đã nạp lên `3 Stack` rồi tiêu hao sạch cả `3 Stack` về `0`, nhận hồi chiêu dài của Tầng 3.
     - Nếu đang trong thời gian hồi chiêu (`now < skillCooldownUntilTick`): chặn không cho bắt đầu vận công ở `use()` (tránh tốn nhịp và không nuốt stack ngoài ý muốn).
   - **Tương tác mob:** `interactLivingEntity` tiếp tục trả về `InteractionResult.PASS` để chuột phải vào mob luôn đi vào `use()` vận công bình thường.

---

### 1.2. Thông số chi tiết 3 Tầng Đường Kiếm Khí (tất cả đều là chém ngang quét về phía trước)

Tất cả 3 tầng đều phóng ra **1 đường kiếm khí nằm ngang** (nghiêng nhẹ `±6°` tùy góc nhìn cho tự nhiên) quét thẳng về phía trước theo tâm ngắm và gây sát thương mọi kẻ địch hợp lệ (`WeaponTargeting.isHostile`) trên đường bay:

| Thông số | Tầng 1 — *Thanh Phong Kiếm Khí* | Tầng 2 — *Bán Nguyệt Hoành Trảm* | Tầng 3 — *Nhật Nguyệt Phá Không Trảm* |
| :--- | :---: | :---: | :---: |
| **Stack tiêu hao** | **1 Stack** (`100 Qi`) | **2 Stack** (`200 Qi`) | **3 Stack** (`300 Qi`) |
| **Kích thước (`W × H × T`)** | **`2.6 × 0.9 × 0.22` block** (mỏng, gọn, sắc) | **`4.2 × 1.2 × 0.40` block** (dày, rộng rõ rệt) | **`6.8 × 1.7 × 0.72` block** (cực to, cực sắc, cực mạnh) |
| **Tốc độ bay** | `1.50 block/tick` | `1.80 block/tick` | `2.25 block/tick` |
| **Tầm bay tối đa** | **`15.0 block`** (`10 ticks`) | **`22.0 block`** (`13 ticks`) | **`36.0 block`** (`16 ticks`) |
| **Sát thương gốc** | **`1.55× Attack Damage`** (yếu – trung bình) | **`2.85× Attack Damage`** (trung bình – cao) | **`5.00× Attack Damage`** (bùng nổ: cao – rất cao) |
| **Xuyên giáp (theo Stage)** | `15% / 20%–30% / 35%` | `15% / 20%–30% / 35%` | `15% / 20%–30% / 35%` |
| **Xuyên vật thể (block/tường)** | **KHÔNG** (`pierceBlocks = false`) | **KHÔNG** (`pierceBlocks = false`) | **CÓ** (`pierceBlocks = true` — xuyên tường/cột/địa hình) |
| **Suy giảm sát thương theo khoảng cách** | **CÓ**: tuyến tính `100% → 45%` (`Mth.lerp(d / 15.0, 1.00f, 0.45f)`) | **CÓ**: tuyến tính `100% → 55%` (`Mth.lerp(d / 22.0, 1.00f, 0.55f)`) | **KHÔNG**: cố định **`100%`** suốt cả `36.0 block`! |
| **Visual theo khoảng cách** | Mảnh & mờ dần (`scale 1.0 → 0.55`, `alpha 1.0 → 0.40`) | Thu nhỏ & mờ nhẹ (`scale 1.0 → 0.68`, `alpha 1.0 → 0.55`) | Giữ nguyên **100% kích thước & độ rực** đến 2 tick cuối |
| **Poise lên Warden Dragon** | `+12 Poise` | `+28 Poise` | **`+55 Poise`** |
| **Trảm Thanh Ba (chém Sonic Roar)** | Không | Cắt giảm `50%` sát thương Sonic & ngắt chuỗi nếu đang mở cửa sổ | Xẻ tan hoàn toàn Sonic Roar + phản chấn `1.8×` vào rồng + đẩy vỡ Poise |
| **Cooldown (Stage I–II / Stage III)** | **`20t` (`1.0s`) / `16t` (`0.8s`)** | **`50t` (`2.5s`) / `40t` (`2.0s`)** | **`120t` (`6.0s`) / `100t` (`5.0s`)** |

**Ví dụ sát thương thực tế (trước giáp, đã gồm xuyên giáp tách `indirectMagic`):**
- Stage I (`10.0 AD`): Tầng 1 ≈ `15.5` (xa nhất `7.0`) · Tầng 2 ≈ `28.5` (xa nhất `15.7`) · Tầng 3 = **`50.0`** không đổi suốt `36` block!
- Stage II (`12.0 AD`): Tầng 1 ≈ `18.6` (xa nhất `8.4`) · Tầng 2 ≈ `34.2` (xa nhất `18.8`) · Tầng 3 = **`60.0`** không đổi + Solar Scorch / Lunar Execute!
- Stage III (`14.0 AD`, Crit `15%` `×1.5`, + Song Ảnh `+35%`): Tầng 1 ≈ `21.7` · Tầng 2 ≈ `39.9` · Tầng 3 = **`70.0`** + Song Ảnh **`24.5`** = **`94.5`** (chưa tính Crit / Hành Quyết / Sát Long)!

> Lưu ý: Với Warden Dragon (`DAMAGE_TAKEN_MULTIPLIER = 0.24F`, Shatter `0.62F`, Core Vent `0.90F`), một phát Tầng 3 Stage III trúng lúc thường gây ~`22.7` eHP, trúng lúc vỡ Poise gây ~`58.6` eHP — cực kỳ xứng đáng vũ khí trấn phái nhưng không phá game / không one-shot boss!

---

### 1.3. Kiến trúc Thực Thể Kiếm Khí Bay Thực (`EclipseSwordQiEntity` + `EclipseSwordQiRenderer`)

Thay vì `launchSwordQiWave(...)` quét instant line như v3.0.0, tạo thực thể projectile thực sự:

1. **Đăng ký mới trong `ModEntities.java`:**
   - `ECLIPSE_SWORD_QI`: `EntityType.Builder.<EclipseSwordQiEntity>of(EclipseSwordQiEntity::new, MobCategory.MISC)`
   - `.sized(0.5f, 0.5f).clientTrackingRange(64).updateInterval(1).fireImmune()`
2. **File mới: `src/main/java/com/ember/duality/eclipse/EclipseSwordQiEntity.java`:**
   - **SynchedEntityData:**
     - `TIER` (`Integer`: `1`, `2`, `3`)
     - `STAGE` (`Integer`: `1`, `2`, `3`)
     - `BRANCH` (`Integer`: `0 = neutral/absolute`, `1 = solar`, `2 = lunar`)
     - `IS_ECHO` (`Boolean`: đường kiếm khí Song Ảnh Stage III Tầng 3)
     - `MAX_RANGE` (`Float`: `15.0f / 22.0f / 36.0f`)
     - `HALF_WIDTH` (`Float`: `1.3f / 2.1f / 3.4f`)
     - `HALF_HEIGHT` (`Float`: `0.45f / 0.60f / 0.85f`)
     - `DIR_YAW` (`Float`), `DIR_PITCH` (`Float`), `ROLL_DEG` (`Float` — nghiêng nhẹ `±6°`)
   - **Server-only state:** `UUID ownerUuid`, `float baseDamage`, `float armorPierce`, `float traveledDist`, `double speed`, `int maxLifeTicks`, `int lastWallSlashTick`, `Set<Integer> hitEntityIds` (chống hit lặp cùng 1 mob).
   - **Vòng lặp `tick()`:**
     1. Nếu `level().isClientSide`: cập nhật `xo/yo/zo`, tiến vị trí theo `deltaMovement` cho mượt mà giữa các gói sync, spawn particle viền nhẹ nếu `tier == 3` và gần mặt đất (`<= 1.6b`).
     2. Trên server:
        - Lấy `prevPos = position()`, `step = getDeltaMovement()`, `nextPos = prevPos.add(step)`.
        - **Kiểm tra va chạm block:**
          - **Tầng 1 & Tầng 2 (`pierceBlocks = false`):** Bắn 3 tia `ClipContext.Block.COLLIDER` (tâm + 2 mép trái/phải thu hẹp `±0.45 * halfWidth` dọc vector `right`). Bỏ qua block non-solid/cỏ/hoa tự động vì dùng `COLLIDER`. Nếu trúng → gọi `onBlockImpact(hitPos)` (văng tia lửa tán khí + `SoundEvents.STONE_HIT` / `ECLIPSE_PARRY` âm nhẹ) rồi `discard()` ngay (chỉ quét entity trong đoạn từ `prevPos` tới `hitPos` trước khi hủy!).
          - **Tầng 3 (`pierceBlocks = true`):** KHÔNG `discard()` khi xuyên tường! Kiểm tra block tại tâm `nextPos` — nếu `isSolidRender` / có collision shape và `tickCount - lastWallSlashTick >= 2` → đặt `lastWallSlashTick = tickCount`, phát tia lửa rạch đá + particle `ELECTRIC_SPARK`/`SOUL_FIRE_FLAME` (tối đa 4–6 hạt, không mù mắt) ngay điểm xuyên tường. Ngoài ra kiểm tra block ngay dưới `nextPos` trong khoảng `1.6 block` → cày vệt lửa/bụi kiếm khí dọc mặt đất!
        - **Swept Horizontal Ribbon Entity Collision (chống xuyên hụt mob tốc độ cao):**
          - Dựng AABB bao trùm đoạn `prevPos → nextPos` mở rộng theo `halfWidth + 0.5` ngang và `halfHeight + 0.5` dọc.
          - Với mỗi `LivingEntity` hợp lệ (`WeaponTargeting.isHostile(owner, e)` và chưa có trong `hitEntityIds`):
            - Kiểm tra khoảng cách chiếu dọc `dir` (nằm trong `[-0.3, stepLen + 0.4]`), độ lệch ngang theo vector `right` (`<= currentHalfWidth + e.getBbWidth() * 0.55`) và độ lệch dọc `<= halfHeight + e.getBbHeight() * 0.55` (để đúng hình lưỡi kiếm nằm ngang, không ăn góc chéo của AABB!).
            - Nếu trúng → thêm vào `hitEntityIds`:
              - Tính `distScale = (tier == 3) ? 1.0f : computeFalloff(tier, distAtHit, maxRange)`.
              - Tính `dmg = baseDamage * distScale` (cộng `Dragon Slayer`, `Lunar Execute`, `Crit` Stage III).
              - Gọi `EclipseBladeItem.dealSplitSkillDamage(owner, e, dmg, armorPierce)` bên trong `runInMartialSkill(...)`.
              - Bật tia lửa cắt + âm thanh xoẹt trúng mục tiêu ngay đúng khoảnh khắc lưỡi kiếm chạm vào mob!
              - Áp dụng hiệu ứng Stage (`Solar Scorch`, `Solar Heal`, `Lunar Lifesteal`, `Slowness II`), cộng Poise Warden Dragon (`+12 / +28 / +55`), và kiểm tra **Trảm Thanh Ba** nếu trúng `WardenDragonEntity` trong cửa sổ Sonic Roar.
        - Cộng `traveledDist += step.length()`. Nếu `traveledDist >= maxRange` hoặc `tickCount >= maxLifeTicks` → `discard()`.
   - **Không lưu persistence lâu dài:** projectile kiếm khí tự hủy (`shouldBeSaved() = false` hoặc `discard()` khi reload) để không rác save file.
3. **File mới: `src/main/java/com/ember/duality/eclipse/client/EclipseSwordQiRenderer.java`:**
   - Đăng ký trong `ModClientEvents` (`EntityRenderersEvent.RegisterRenderers`).
   - Sử dụng `EclipseBladeRenderTypes.VFX_ADDITIVE` và `EclipseBladeRenderTypes.VFX_DARK_CORE` (zero `Sampler2` warnings).
   - `getTextureLocation` trả về texture trắng/placeholder hợp lệ, render toàn bộ bằng coded-geometry 3D uốn cong hình bán nguyệt nằm ngang (từ `Mth.lerp(partialTick, xo, x)` để bay siêu mượt ở 60–144 FPS):
     - **Tầng 1:** 1 lõi trắng nóng mảnh + 1 lưỡi bán nguyệt mỏng, thu gọn & mờ dần về cuối tầm.
     - **Tầng 2:** 1 lõi trắng nóng + 1 lưỡi bán nguyệt rộng dày + 2 vệt gió kéo đuôi nhẹ.
     - **Tầng 3:** 3 lớp cực kỳ nổi bật — lõi trắng nóng rực + **lưỡi đen Nhật Thực (`VFX_DARK_CORE`)** tạo độ sắc tương phản + 2 dải hào quang bán nguyệt rộng `6.8 block` kèm vệt gió rạch không khí, giữ 100% độ sáng/độ rộng suốt đường bay và tan gọn trong 2 tick cuối.
   - Bảng màu theo Stage/Branch:
     - **Stage I:** Bạch Kim – Vàng nhạt & Tím nhạt.
     - **Stage II Solar:** Lõi trắng nóng + Vàng Lửa Mặt Trời (`#FFB82E` / `#FFE67A`).
     - **Stage II Lunar:** Lõi đen Nhật Thực + Tím Hư Không (`#A838FF` / `#E085FF`).
     - **Stage III Absolute:** Lõi đen Nhật Thực sắc + **Song Sắc Vàng (mép trên/trước) & Tím (mép dưới/sau) cuộn xoáy**; đường **Song Ảnh** (`IS_ECHO = true`) đảo ngược pha Vàng/Tím, rộng `70%` bản chính.
4. **Cơ chế helper toán học thuần (không import Minecraft) trong `EclipseMartialState.java`:**
   - `resolveHybridChargeProgress(...)`: tính chính xác số tầng đạt được và thời gian tới nấc kế tiếp dựa trên `(initialStacks, holdTicks)`.
   - `computeSwordQiFalloff(int tier, double distanceTraveled, double maxRange)`: `tier == 3` luôn trả về `1.0f`; `tier == 1` lerp `1.00f → 0.45f`; `tier == 2` lerp `1.00f → 0.55f`.
   - `swordQiCooldownTicks(int tier, int stage)`: `20/50/120` (Stage I–II), `16/40/100` (Stage III).
   - `qiCostForTier(int tier)`: `tier * 100`.
   - `swordQiDamageMultiplier(int tier)`: `1.55f / 2.85f / 5.00f`.
   - `swordQiPoise(int tier)`: `12.0f / 28.0f / 55.0f`.

---

## Pillar 2 — Cảm Giác Vận Công Đơn Giản & Bản Sắc 3 Giai Đoạn Rèn

### 2.1. Cảm giác Vận Công 3 nấc gọn nhẹ (đơn giản, không rối mắt)

- **Tư thế 1P (`EclipseBladeItemRenderer.java`):**
  - Khi người chơi đang giữ RMB với `EclipseBladeItem` (`mc.player.isUsingItem()`), xoay nhẹ thanh kiếm nghiêng sang tư thế chuẩn bị chém ngang (~`15°–20°`) — không rung giật camera, không che tầm ngắm.
  - Tăng sáng dịu `BLADE_AURA` theo tầng vận công hiện tại (`tier 1 → 0.65`, `tier 2 → 0.80`, `tier 3 → 0.95` + viền màu đúng Stage).
- **HUD 3 hạt tối giản (`EclipseBladeHudOverlay.java`):**
  - Giữ đúng 3 hạt Kiếm Ý mảnh nằm ngay dưới tâm ngắm:
    - Mỗi hạt ứng với `1 Stack` (`0..100`, `100..200`, `200..300`).
    - Hạt đã đầy stack sáng rõ; hạt đang nạp từ việc giữ RMB chạy mượt; vừa chạm nấc `1 / 2 / 3` thì hạt đó sáng bừng theo màu Stage.
    - Dưới 3 hạt thêm **1 thanh mảnh `2px`** hiện khi đang giữ RMB (tiến độ tới nấc kế tiếp) hoặc khi đang cooldown sau khi phóng kiếm khí (xám mờ rút về 0 rồi ẩn).
    - Tự ẩn hoàn toàn khi không cầm kiếm hoặc `qi == 0 && !charging && !onCooldown`.
- **Âm thanh 3 nấc gọn gàng (tái dùng đúng SFX `v3.0.0` sẵn có trong `ModSounds.java`):**
  - Bắt đầu giữ RMB: `ECLIPSE_QI_CHARGE` (`volume 0.45`, `pitch 0.90`).
  - Vừa đạt Tầng 1: `ECLIPSE_QI_CHARGE` (`volume 0.55`, `pitch 1.00`).
  - Vừa đạt Tầng 2: `ECLIPSE_QI_CHARGE` (`volume 0.65`, `pitch 1.20`).
  - Vừa đạt Tầng 3 (Full): **`ECLIPSE_PERFECT_PING`** ("KENG!" trong vắt, `volume 0.90`, `pitch 1.05`).
  - Khi thả phóng kiếm khí:
    - Tầng 1: `ECLIPSE_WAVE` (`volume 0.70`, `pitch 1.25`).
    - Tầng 2: `ECLIPSE_WAVE` (`volume 0.90`, `pitch 0.95`).
    - Tầng 3: `ECLIPSE_WAVE` (`volume 1.00`, `pitch 0.75`) + `ECLIPSE_DETONATE_BALANCE` (`volume 0.60`, `pitch 1.15`).

### 2.2. Bản sắc 3 Giai Đoạn Rèn (`LegendaryStage`)

| Giai đoạn | Chỉ số vũ khí | Màu Kiếm Khí | Hiệu ứng riêng biệt |
| :--- | :--- | :--- | :--- |
| **Stage I — Eclipse Blade** | `10.0 AD`, `1.80 Spd`, `+0.50 Reach`, `15% Pierce`, `2031 Dur` | **Bạch Kim – Nhật Nguyệt** (vàng/tím dịu) | Bộ 3 tầng Kiếm Khí chuẩn + `Trảm Thanh Ba` Tầng 2–3 |
| **Stage II — Solar Ascendant (Nhật Viêm)** | `12.0 AD`, `1.90 Spd`, `+0.75 Reach`, `20% Pierce`, `2500 Dur` | **Vàng Lửa Mặt Trời** | Combo & Kiếm Khí gây **`Solar Scorch`** (`-20%` giáp + DoT `2.5/s` trong `4s`). Riêng **Kiếm Khí Tầng 3** trúng địch hồi **`+4 HP`** (`+1 HP` mỗi mục tiêu thêm, tối đa `8 HP`) và xóa 1 debuff xấu |
| **Stage II — Lunar Descendant (U Nguyệt)** | `12.0 AD`, `1.95 Spd`, `+0.50 Reach`, `30% Pierce`, `2500 Dur` | **Tím Hư Không lõi đen** | Hút máu **`10%`** melee / **`15%`** kiếm khí (tối đa `8 HP`/nhát). **Hành Quyết:** **`+35%` sát thương** + `Slowness II (3s)` lên mục tiêu dưới `40% HP` |
| **Stage III — Eclipse Absolute (Nhật Thực Tuyệt Đối)** | `14.0 AD`, `2.00 Spd`, `+1.00 Reach`, `35% Pierce`, **`Unbreakable`**, `+15% Crit (1.5×)` | **Song Sắc Nhật–Nguyệt** (lõi đen + viền Vàng/Tím cuộn xoáy) | Kế thừa toàn bộ cả hiệu ứng Solar lẫn Lunar. **Song Ảnh Tầng 3:** sau `4 ticks` (`0.20s`) kể từ khi phóng Tầng 3, tự phóng thêm **1 đường kiếm khí Song Ảnh** (`IS_ECHO = true`, rộng `70%`, màu đảo pha, xuyên tường, không falloff) gây thêm **`35%` sát thương**! Giữ `Nhật Thực Hộ Mệnh` (anti-one-shot CD 45s) |

> Tương thích: Đảm bảo khi chuyển từ `v3.0.0` sang `v3.1.0`, `PendingEcho` cũ được đổi/hỗ trợ `PendingWaveEcho` (lưu `triggerTick`, `origin`, `yaw`, `pitch`, `damage`, `armorPierce`, `stage`, `branch`) để phóng thực thể `EclipseSwordQiEntity` `IS_ECHO = true` nối đuôi đúng `4 ticks` sau. Xóa `PendingWaveEcho` khi người chơi chết/hồi sinh.

---

## Pillar 3 — Công Thức Forge Rõ Ràng Trong JEI & Dọn Gọn Tooltip

### 3.1. Nguyên nhân gốc khiến Forge của Eclipse Blade khó hiểu & ẩn trong JEI
- Hiện tại `src/main/resources/data/duality/recipes/legendary_upgrade.json` chỉ có `{ "type": "duality:legendary_upgrade" }` trỏ vào `LegendaryUpgradeRecipe extends CustomRecipe`.
- Trong Forge/Minecraft 1.20.1, `CustomRecipe#isSpecial()` trả về `true` và không có danh sách `ingredients`/`result` tường minh → **JEI, EMI, REI và Vanilla Recipe Book đều ẩn toàn bộ công thức nâng cấp Eclipse Blade, Aethernox Bow và 9 Awakened Tridents**.
- Hệ quả trước đây phải nhét chữ công thức dài dòng qua `ForgeTooltip.appendNextForge(...)` vào tooltip thanh kiếm.

### 3.2. Thiết kế `LegendaryForgeRecipe` (100% tương thích JEI/EMI/REI, KHÔNG cần cài thêm dependency)

1. **Tạo `src/main/java/com/ember/duality/item/LegendaryForgeRecipe.java` (mở rộng `ShapelessRecipe` hoặc `CraftingRecipe`):**
   - `isSpecial()` trả về **`false`** → JEI/EMI/REI tự động index và vẽ đúng lưới 3×3 / Shapeless Crafting Table!
   - JSON schema rõ ràng cho từng công thức:
     ```json
     {
       "type": "duality:legendary_forge",
       "group": "duality:eclipse_blade_forge",
       "input_weapon": {
         "item": "duality:eclipse_blade",
         "stage": 1
       },
       "ingredients": [
         { "item": "duality:divine_core" },
         { "item": "duality:celestial_ingot" },
         { "item": "duality:dragon_soul" },
         { "item": "duality:dawnblade_sigil" }
       ],
       "result": {
         "item": "duality:eclipse_blade",
         "stage": 2,
         "branch": "holy"
       }
     }
     ```
     (Cho phép `"branch"` tùy chọn ở `input_weapon` và `result`; với Awakened Trident dùng `"awakened": true`.)
   - `getIngredients()` trả về `NonNullList<Ingredient>`: phần tử đầu tiên là `Ingredient.of(sampleInputWeaponWithNbt)` (để JEI hiện đúng icon/tên tầng đầu vào), tiếp theo là toàn bộ `ingredients` từ JSON.
   - `getResultItem(RegistryAccess)` trả về bản copy `sampleResultWeaponWithNbt` (đã gắn `duality_stage`, `duality_branch` hoặc `duality_trident_awakened` → JEI hiện đúng tên, màu và model 3D thành phẩm!).
   - `matches(CraftingContainer, Level)`:
     - Kiểm tra đúng **1 vũ khí** khớp `item`, `stage`, `branch` (hoặc `!isAwakened()` với Trident) và **khớp chính xác số lượng từng nguyên liệu** theo từng ô (không chấp nhận nguyên liệu dư thừa!).
   - `assemble(CraftingContainer, RegistryAccess)`:
     - Copy nguyên vẹn `ItemStack` vũ khí gốc (giữ **100% Enchantments, CustomName, Damage, RepairCost, NBT phụ**), sau đó áp dụng `LegendaryStage.upgrade(...)` hoặc `PrimordialTridentItem.setAwakened(copy, true)`.
   - `toNetwork` / `fromNetwork`: đồng bộ đầy đủ qua mạng cho multiplayer.
2. **Đăng ký serializer mới trong `ModRecipeSerializers.java`:**
   - Thêm `LEGENDARY_FORGE` (`"duality:legendary_forge"`).
   - Xóa hoặc thay thế `data/duality/recipes/legendary_upgrade.json` (kiểm tra test cũ trước khi xóa để không vỡ unit test recipe).
3. **Danh sách đầy đủ Recipe JSON tường minh trong `src/main/resources/data/duality/recipes/`:**
   - **Eclipse Blade (6 công thức rõ ràng):**
     1. `eclipse_blade_stage2_solar.json`: `Eclipse Blade (S1)` + `divine_core` + `celestial_ingot` + `dragon_soul` + `dawnblade_sigil` → `Eclipse Blade (S2 Solar)`
     2. `eclipse_blade_stage2_lunar.json`: `Eclipse Blade (S1)` + `corrupted_core` + `void_shard` + `withered_heart` → `Eclipse Blade (S2 Lunar)`
     3. `eclipse_blade_swap_to_lunar.json`: `Eclipse Blade (S2 Solar)` + `transcendent_essence` → `Eclipse Blade (S2 Lunar)`
     4. `eclipse_blade_swap_to_solar.json`: `Eclipse Blade (S2 Lunar)` + `transcendent_essence` → `Eclipse Blade (S2 Solar)`
     5. `eclipse_blade_stage3_from_solar.json`: `Eclipse Blade (S2 Solar)` + `sovereign_echo_heart` + `abyssal_forge_core` + `2× prismatic_gem` + `greater_essence` → `Eclipse Blade (S3 Absolute)`
     6. `eclipse_blade_stage3_from_lunar.json`: `Eclipse Blade (S2 Lunar)` + `sovereign_echo_heart` + `abyssal_forge_core` + `2× prismatic_gem` + `greater_essence` → `Eclipse Blade (S3 Absolute)`
   - **Aethernox Bow (2 công thức rõ ràng):**
     7. `aethernox_bow_stage2.json`: `Aethernox (S1)` + `dusk_fletching` + `aetheric_weave` + `celestial_ingot` + `chrono_fragment` → `Aethernox (S2 Resonant)`
     8. `aethernox_bow_stage3.json`: `Aethernox (S2)` + `sovereign_echo_heart` + `abyssal_forge_core` + `dragon_soul` + `prismatic_gem` → `Aethernox (S3 Eternal)`
   - **Primordial Tridents Awakened (9 công thức rõ ràng):**
     9. `fire_trident_awakened.json`, `water_trident_awakened.json`, `earth_trident_awakened.json`, `lightning_trident_awakened.json`, `ice_trident_awakened.json`, `nature_trident_awakened.json`, `light_trident_awakened.json`, `darkness_trident_awakened.json`, `wind_trident_awakened.json` (mỗi cái: Trident gốc + `2× sovereign_scale` + `sigil` tương ứng + `duality_catalyst`).
   - Lưu ý: kiểm tra `eclipse_blade_smithing.json` (tạo Stage I ở Smithing Table: `eclipse_smithing_template` + `netherite_sword` + `eclipse_fragment`) — đây là vanilla `smithing_transform` nên JEI đã hiển thị sẵn.
4. **Thêm biến thể Stage vào `ModCreativeTab.java` (để người chơi search JEI thấy ngay từng tầng):**
   - Xuất hiện trong Creative Tab Duality: `Eclipse Blade` (S1), `Solar Ascendant` (S2 Solar), `Lunar Descendant` (S2 Lunar), `Eclipse Absolute` (S3), và tương tự `Aethernox Bow` (S1, S2, S3).
   - Người chơi mở JEI tìm `"Eclipse"` sẽ thấy cả 4 tầng, bấm **`R`** xem ngay công thức rèn lên tầng đó, bấm **`U`** xem công thức nâng tiếp lên tầng cao hơn!
5. **Dọn gọn Tooltip `EclipseBladeItem.appendHoverText(...)`:**
   - **XÓA hoàn toàn** dòng gọi `ForgeTooltip.appendNextForge(tooltip, stack)` khỏi `EclipseBladeItem` (đúng yêu cầu: **không ghi công thức rèn trong mô tả kiếm**).
   - Dòng tầng hiện tại hiển thị rõ ràng, nổi bật:
     - `Stage 1/3 — Eclipse Blade`
     - `Stage 2/3 — Solar Ascendant`
     - `Stage 2/3 — Lunar Descendant`
     - `Stage 3/3 — Eclipse Absolute`
   - Phần hướng dẫn lối chơi rút gọn thành 2 dòng dễ đọc (`LMB`: Combo 4 nhát tích Stack · `Hold RMB`: Vận công 1/2/3 Stack chém phóng Kiếm Khí), kèm 1 dòng hiệu ứng Stage hiện tại + phần optional Relic Resonance ngắn gọn.

---

## Pillar 4 — Đại Tu Toàn Bộ AI & Buff Cân Bằng Warden Dragon

### 4.1. Chẩn đoán 5 nguyên nhân gốc khiến Warden Dragon "đần" và xoay vòng vòng trong v3.0.0

| # | Vị trí code hiện tại | Nguyên nhân gốc | Hậu quả thực tế trong game |
| :---: | :--- | :--- | :--- |
| **1** | `WardenDragonAttackGoal.java` (`standoffPoint()`, `STANDOFF_BLOCKS = 6.75D`, `ORBIT_STEP_DEGREES = 36.0D`) | Goal cố tình ép rồng chạy vòng tròn quanh player ở bán kính `6.75` block bất cứ khi nào player ở `< 13.5` block (`CLOSING_DISTANCE_BLOCKS`). | Rồng đi vòng vòng liên tục quanh người chơi thay vì lao thẳng vào đánh. |
| **2** | `WardenDragonAttack.java` (`BITE reach = 1.5`, `CLAW reach = 2.5`) vs `STANDOFF_BLOCKS = 6.75` | Box rồng là `7.5 × 7.5` (`halfWidth = 3.75`). Tầm `BITE` = `3.75 + 1.5 = 5.25b`, tầm `CLAW` = `3.75 + 2.5 = 6.25b` — **CẢ HAI ĐỀU NGẮN HƠN `6.75b`**! | Rồng đứng xoay tròn ở `6.75b` mãi mà **không bao giờ vào tới tầm cắn/cào**! |
| **3** | `WardenDragonAttackGoal.tick()` vs `MoveControl` | `navigation.moveTo(orbitPoint)` xoay thân về tiếp tuyến vòng tròn (lệch `90°`), còn `tick()` lại gọi `lookAt(target)` + `setYBodyRot(desiredYaw)` kéo ngược về player. | Thân rồng rung giật, đánh nhau về hướng xoay, kích hoạt `WD_TURN_LEFT/RIGHT` liên tục. |
| **4** | `WardenDragonBrain.decide()` | Duyệt thẳng enum không phân tách **Melee** vs **Ranged** và không biết player đang đứng đấu hay đang bỏ chạy. | Rồng đứng ngay sát mặt player vẫn có thể gồng bắn chiêu tầm xa hoặc lơ đễnh không tung gap-closer khi player chạy. |
| **5** | `WardenDragonEntity.MOVEMENT_SPEED = 0.30D`, `REPATH_INTERVAL_TICKS = 10` | Đuổi chậm, 0.5s mới tính lại path, không đón đầu hướng chạy của player (Lead Intercept), không có chống kẹt (anti-stuck) hay chống leo cột (anti-pillar-cheese). | Người chơi đi vòng hoặc dựng cột 5 block là rồng kẹt đơ hoặc đuổi không kịp. |

---

### 4.2. Thiết kế AI mới — "Predator Close-Quarters Boss AI"

#### A. `WardenDragonAttackGoal.java` — Xóa hoàn toàn Orbit, chuyển sang Áp Sát Trực Diện
- **Xóa sạch** `STANDOFF_BLOCKS`, `ORBIT_STEP_DEGREES`, `CLOSING_DISTANCE_BLOCKS`, `orbitDirection`, `standoffPoint()`.
- **Direct Aggressive Pursuit + Lead Intercept:**
  - Mục tiêu di chuyển cách player đúng **`MELEE_ENGAGE_DISTANCE = 4.6 block`** trên đường nối thẳng (nằm gọn trong tầm `BITE = 5.95b` và `CLAW = 7.15b`, nhưng vẫn không dẫm đè lên tâm player).
  - Khi `distance > 6.0 block`: tính điểm đón đầu **`predicted = targetPos + clamp(targetHorizVel * 7.0, 4.0 block)`** (~`0.35s` đón đầu hướng chạy của player) để rồng chủ động cắt góc chặn đầu!
  - **Repath động:** `4 ticks` khi `distance <= 18.0b`, `8 ticks` khi `distance > 18.0b`.
- **Single Yaw Authority (sửa dứt điểm lỗi xoay vòng vòng):**
  - **Trạng thái 1 — Đang chạy đuổi (`distance > 6.0b` và `navigation.isInProgress()`):** Để `navigation`/`MoveControl` toàn quyền dẫn hướng `yBodyRot` (chỉ chỉnh nhẹ về mục tiêu nếu gần thẳng hàng, deadzone `5°`, max turn `14°/tick`) — tuyệt đối KHÔNG gọi `setYBodyRot` kéo ngược `90°` chống lại `navigation`!
  - **Trạng thái 2 — Trong tầm cận chiến / gồng chuẩn bị ra đòn (`distance <= 6.5b` hoặc sắp commit chiêu):** `navigation.stop()` trước, sau đó xoay thẳng mặt về `target` với tốc độ `20°/tick` và deadzone `4°`.
  - Ở `WardenDragonEntity.locomotion()`: nâng `TURN_YAW_THRESHOLD` từ `1.5f` → **`3.5f`** và chỉ phát `WD_TURN_LEFT/RIGHT` khi thực sự đang đứng yên quay đầu (không phát rung giật khi bước nhẹ).
- **Theo dõi hành vi mục tiêu & Chống kẹt / Chống Pillar-Cheese:**
  - `fleeTicks`: tăng `+1` mỗi tick khi `distance > 8.0b` VÀ `dot(targetHorizVel, awayFromDragon) > 0.08`, giảm dần `-1` khi không chạy (tối thiểu `0`).
  - `ticksOutOfMelee`: tăng `+1` mỗi tick khi `distance > 10.5b`, reset `0` khi vào `<= 8.0b`.
  - `elevatedTargetTicks`: tăng `+1` mỗi tick khi `target.getY() - dragon.getY() > 4.5b`. `targetElevated = elevatedTargetTicks >= 30` (`1.5s`).
  - `stuckTicks`: nếu đang đuổi (`distance > 6.5b` và không bận clip) mà 16 tick liên tiếp khoảng cách không giảm `>= 0.4 block` → ưu tiên kích hoạt ngay `DASH` / `DIVE_RISE` (hoặc nhảy vượt bậc nhỏ `getJumpControl().jump()`).

#### B. `WardenDragonBrain.java` — Bộ Não 3 Chế Độ Rõ Ràng (vẫn 100% pure Java testable!)

Thêm tham số ngữ cảnh (giữ overload cũ cho tương thích nếu cần):
```java
public record TargetBehavior(
        boolean playerFleeing,
        boolean targetElevated,
        boolean stuckPursuing,
        int ticksOutOfMelee) {}
```

**Định nghĩa `playerFleeing` (chỉ true khi player thực sự bỏ chạy):**
`distance > 8.0b` VÀ thỏa ít nhất 1 trong 3:
1. `fleeTicks >= 10` (`0.5s` chủ động chạy ngược xa khỏi rồng), HOẶC
2. `ticksOutOfMelee >= 30` (`1.5s` giữ khoảng cách ngoài `10.5b`), HOẶC
3. `distance > 16.0b` hoặc `targetElevated == true`.

**Nhóm kỹ năng tách bạch rõ ràng:**
- **Ranged-Only (CHỈ mở khi ở Chế độ 3):** `SONIC_ROAR`, `ELEMENTAL_BREATH`, `SCULK_TENDRIL_CAST`, `CRYSTAL_ERUPTION`.
- **Gap-Closers:** `DASH`, `DIVE_RISE`.
- **Melee / Arena:** `BITE`, `CLAW_L`, `CLAW_R`, `HIND_CLAW_L`, `HIND_CLAW_R`, `TAIL_SWEEP_L`, `TAIL_SWEEP_R`, `GROUND_POUND`, `PUNISHMENT_SWEEP`, `SCULK_BURST`, `ELEMENTAL_POUND`, `STONE_GRAB`, `CORE_VENT`, `WORLD_BREAK`.

**Luật quyết định theo 3 chế độ (ưu tiên tuyệt đối cận chiến):**
1. **Chế độ 1 — Cận Chiến (`distance <= 8.0b` và `!targetElevated`):**
   - **KHÓA 100% nhóm Ranged** (không bắn `SONIC_ROAR` / `ELEMENTAL_BREATH` / `CRYSTAL_ERUPTION` / `SCULK_TENDRIL_CAST` ngay trước mặt!).
   - Thứ tự: (a) Chain nối tiếp (`CLAW_L → CLAW_R → BITE`, `HIND_CLAW_L → HIND_CLAW_R`, `TAIL_SWEEP_L → TAIL_SWEEP_R`) → (b) Chống vây / Ultimate (`WORLD_BREAK` ở Enraged hoặc `PUNISHMENT_SWEEP` khi `>= 2` mục tiêu) → (c) Quét sau lưng (`TAIL_SWEEP_L/R`, `HIND_CLAW_L/R` khi `|bearing| >= 105°`) → (d) Vòng xoay cận chiến với `RECENT_MEMORY = 3`.
2. **Chế độ 2 — Áp Sát Chủ Động (`8.0b < distance <= 16.0b` và `!playerFleeing`):**
   - **KHÓA nhóm Ranged**, rồng chạy nước rút (`WD_RUN`) áp sát thẳng!
   - Nếu `WRATH+` và `DASH`/`DIVE_RISE` sẵn sàng (và player nằm trong góc phía trước `<= 45°`) → tung ngay **Gap-Closer** lao thẳng tới mặt player.
3. **Chế độ 3 — Trừng Phạt Bỏ Chạy (`playerFleeing || distance > 16.0b || targetElevated || stuckPursuing`):**
   - Nếu `!targetElevated && distance <= 18.0b` và `DASH`/`DIVE_RISE` sẵn sàng → vẫn **ưu tiên Gap-Closer trước** để đuổi sát (hoặc gỡ kẹt).
   - Khi player chạy quá xa, leo cột cao, hoặc gap-closer đang hồi chiêu → **mở khóa nhóm Ranged trừng phạt**:
     - `SCULK_TENDRIL_CAST` (Phase III: trói chân làm chậm để rồng lao tới).
     - `SONIC_ROAR` (Phase I+: tia sóng âm trừng phạt chạy xa/leo cột — giữ nguyên cửa sổ `36..62t` để Eclipse Blade Tầng 2–3 chém **Trảm Thanh Ba**!).
     - `ELEMENTAL_BREATH` (Phase II+: luồng hơi thở Darkness chặn đường).
     - `CRYSTAL_ERUPTION` (Phase III+: nổ pha lê ngay dưới vị trí player đang chạy).

---

### 4.3. Bảng Buff Warden Dragon (mạnh hơn, nguy hiểm hơn nhưng vẫn cân bằng công bằng)

| Thông số | `v3.0.0` (Cũ) | `v3.1.0` (Mới) | Lý do cân bằng |
| :--- | :---: | :---: | :--- |
| `DAMAGE_TAKEN_MULTIPLIER` | `0.30F` (~3,413 eHP) | **`0.24F` (~4,266 eHP)** | Kéo dài nhịp boss fight xứng tầm Godlike cuối game |
| `RESONANCE_SHATTER_DAMAGE_MULTIPLIER` | `0.65F` (~2.17×) | **`0.62F` (~2.58×)** | Thưởng lớn hơn nữa khi người chơi phá vỡ Poise bằng Eclipse Blade! |
| `CORE_VENT_VULNERABILITY` | `0.90F` | **`0.90F` (~3.75×)** | Giữ cửa sổ trừng phạt rủi ro cao/thưởng cao |
| `PHASE_TRANSITION_DAMAGE_MULTIPLIER` | `0.15F` | **`0.15F`** | Giữ giáp gầm chuyển phase |
| `ARMOR / ARMOR_TOUGHNESS` | `10.0 / 6.0` | **`14.0 / 10.0`** | Tôn vinh chỉ số xuyên giáp của Eclipse Blade & endgame gear |
| `ATTACK_DAMAGE` (Melee) | `30.0` | **`36.0`** | Đau rõ rệt trước full Netherite/Duality, không one-shot |
| `SONIC_DAMAGE` | `10.0F` | **`13.0F`** | Phạt đích đáng việc bỏ chạy/leo cột, không spam cận chiến |
| `MOVEMENT_SPEED` | `0.30D` | **`0.35D`** | Áp sát thực sự nhanh & đáng sợ |
| `approachSpeed` (4 phase) | `1.00 / 1.05 / 1.10 / 1.15` | **`1.08 / 1.16 / 1.24 / 1.32`** | Chuyển mượt sang `WD_RUN` đuổi sát gót ở mọi phase |
| `cadenceReliefTicks` (4 phase) | `0 / 4 / 8 / 12` | **`2 / 6 / 10 / 14`** | Tăng nhịp áp lực theo từng phase |
| `MIN_DECISION_GAP_TICKS` | `6` | **`4`** | Nhanh tay hơn nhưng vẫn có cửa sổ thở sau mỗi đòn |
| `BITE` reach (`BODY_SURFACE`) | `1.5` (`5.25b` từ tâm) | **`2.2` (`5.95b` từ tâm)** | Khớp box `7.5×7.5` & luôn lớn hơn `MELEE_ENGAGE_DISTANCE = 4.6b` |
| `CLAW_L / CLAW_R` reach (`BODY_SURFACE`) | `2.5` (`6.25b` từ tâm) | **`3.4` (`7.15b` từ tâm)** | Cào sải tay đúng tầm hình học mô hình rồng |
| `STONE_GRAB` reach (`BODY_SURFACE`) | `3.0` (`6.75b` từ tâm) | **`3.6` (`7.35b` từ tâm)** | Bắt người chơi rõ ràng hơn trong cận chiến |
| `DASH` (`selectionReach` / `dashSpeed`) | `16.0 / 0.8` | **`18.0 / 1.05`** | Lao húc nhanh, dứt khoát khi người chơi lùi xa |
| `DIVE_RISE` `selectionReach` | `14.0` | **`18.0`** | Dùng làm gap-closer đuổi xa/chặn leo cột hiệu quả |

---

## Thứ Tự Triển Khai (4 Phase)

### Phase A — Eclipse Blade 2 Nút & Thực Thể Kiếm Khí 3 Tầng
1. Cập nhật `EclipseMartialState.java` (xóa Parry/Riposte/Dash/Harmony/Perfect; thêm Hybrid Charge Timing, Sword Qi falloff/range/width/cost/cooldown/poise).
2. Cập nhật `EclipseMartialData.java`, `EclipseMartialSyncPacket.java`, `EclipseMartialClientState.java`, `EclipseMartialVfxPacket.java` (bổ sung `cooldownRemainingTicks`, `PendingWaveEcho`).
3. Tạo mới `EclipseSwordQiEntity.java` + `EclipseSwordQiRenderer.java` và đăng ký trong `ModEntities.java` + `ModClientEvents.java`.
4. Cập nhật `EclipseBladeItem.java` + `EclipseBladeEvents.java` (chỉ còn LMB combo + Hold RMB vận công 3 tầng; `Song Ảnh` phóng thực thể thứ 2 sau `4t`; giữ `IN_MARTIAL_SKILL` guard).
5. Cập nhật `EclipseBladeItemRenderer.java` (tư thế 1P nghiêng nhẹ khi giữ RMB) + `EclipseBladeHudOverlay.java` (3 hạt + thanh tiến độ/cooldown mảnh).

### Phase B — Forge & JEI Rõ Ràng + Dọn Tooltip
1. Tạo `LegendaryForgeRecipe.java`, đăng ký `ModRecipeSerializers.LEGENDARY_FORGE`.
2. Tạo đủ **17 file JSON** tường minh (6 Eclipse Blade + 2 Aethernox Bow + 9 Awakened Tridents) và thay thế `legendary_upgrade.json`.
3. Thêm biến thể Stage NBT cho Eclipse Blade & Aethernox Bow trong `ModCreativeTab.java`.
4. Xóa `ForgeTooltip.appendNextForge(...)` khỏi `EclipseBladeItem.appendHoverText(...)`, rút gọn tooltip chỉ hiện tầng hiện tại + điều khiển 2 nút + hiệu ứng Stage + Relic Resonance.
5. Cập nhật `src/main/resources/assets/duality/lang/en_us.json` và đồng bộ Patchouli guide book liên quan đến Eclipse Blade & Forge.

### Phase C — Đại Tu AI & Buff Cân Bằng Warden Dragon
1. Cập nhật `WardenDragonAttack.java` (buff `SONIC_DAMAGE`, sửa `BITE`/`CLAW`/`STONE_GRAB`/`DASH`/`DIVE_RISE`).
2. Cập nhật `WardenDragonBossPhase.java` (buff `approachSpeed` và `cadenceReliefTicks`).
3. Cập nhật `WardenDragonBrain.java` (thêm `TargetBehavior`, khóa Ranged trong Melee/Approach, mở Ranged chỉ khi `playerFleeing`/`targetElevated`/`distance > 16`, ưu tiên Gap-Closer).
4. Cập nhật `WardenDragonAttackGoal.java` (xóa hoàn toàn Orbit/Standoff, thêm Direct Pursuit + Lead Intercept + Single Yaw Authority + Anti-Stuck + Anti-Pillar-Cheese).
5. Cập nhật `WardenDragonEntity.java` (`DAMAGE_TAKEN_MULTIPLIER = 0.24F`, `RESONANCE_SHATTER = 0.62F`, `ARMOR = 14`, `ARMOR_TOUGHNESS = 10`, `ATTACK_DAMAGE = 36`, `MOVEMENT_SPEED = 0.35`, `TURN_YAW_THRESHOLD = 3.5f`) và hỗ trợ `Trảm Thanh Ba` từ `EclipseSwordQiEntity` Tầng 2/3 trong `WardenDragonPoise.java` / `WardenDragonEntity.java`.

### Phase D — Kiểm Thử Tự Động & Kiểm Chứng Thực Tế Trong Game
1. **Unit tests (`.\gradlew.bat jar test --no-daemon`):**
   - `EclipseMartialStateTest`: cập nhật & bổ sung test hybrid charge từ `0/1/2/3` stack, thả sớm giữ stack dư, cooldown tăng theo tầng (`20/50/120`, Stage III `16/40/100`), không còn parry/dash.
   - `EclipseSwordQiPhysicsTest` (mới): kiểm tra falloff tuyến tính Tầng 1 (`1.0 → 0.45`) & Tầng 2 (`1.0 → 0.55`), Tầng 3 luôn `1.0` suốt `36` block, `pierceBlocks` chỉ `true` ở Tầng 3, không double-hit cùng 1 entity.
   - `LegendaryForgeRecipeJeiContractTest` (mới): kiểm tra `isSpecial() == false`, parse đủ 17 recipe JSON, `getIngredients()` chứa vũ khí đúng NBT tầng đầu vào, `getResultItem()` trả về đúng NBT tầng đích, `assemble()` giữ nguyên Enchantments/CustomName/Damage.
   - `WardenDragonBrainPredatorAiTest` (mới): kiểm tra khóa 100% Ranged khi `distance <= 8.0b`, khóa Ranged khi đang `Approach` (`8..16b` và `!fleeing`), mở Ranged khi `playerFleeing` hoặc `targetElevated`, ưu tiên `DASH`/`DIVE_RISE` khi đuổi/kẹt, mọi tầm melee (`BITE`/`CLAW`/`STONE_GRAB`) lớn hơn `MELEE_ENGAGE_DISTANCE (4.6b)`.
2. **Chạy thực tế `runClientSolo` & chụp ảnh kiểm chứng:**
   - Eclipse Blade: chụp **3 đường Kiếm Khí Tầng 1 / Tầng 2 / Tầng 3** đang bay thực (Tầng 1 mỏng mờ dần, Tầng 2 dày rộng, Tầng 3 khổng lồ song sắc + **chém xuyên tường đá** để lại vệt rạch!), kèm ảnh **HUD vận công 3 nấc** & **tự vận công từ 0 stack**.
   - Forge & JEI: chụp **tooltip Eclipse Blade gọn sạch** (chỉ hiện tầng hiện tại, không còn chữ công thức), kiểm chứng Crafting Table nâng cấp Stage I → II Solar → II Lunar (swap) → III Absolute giữ nguyên Enchantment, và Creative Tab hiện đủ 4 biến thể tầng.
   - Warden Dragon: triệu hồi trong bãi đất trống, quay/chụp cảnh rồng **chủ động lao thẳng áp sát cào/cắn (không xoay vòng tròn)** khi đứng gần, **chuyển sang bắn `SONIC_ROAR`/tầm xa** khi chạy xa khỏi `16b` hoặc leo cột, và cảnh **Eclipse Blade Tầng 3 xẻ Sonic Roar / làm vỡ Poise rồng**.
   - Kiểm tra `run-client/logs/latest.log`: `0 ERROR`, `0 StackOverflowError`, `0 NullPointerException`, `0 Sampler2` warning.
3. **Bàn giao:** Xóa JAR cũ, cập nhật `gradle.properties` → `3.1.0` (khi triển khai), cập nhật tài liệu trạng thái `.Codex/`, build `duality-3.1.0.jar`, commit chọn lọc & push lên GitHub.

---

## Các Điểm Chờ Anh Duyệt Trước Khi Code
1. Mốc thời gian vận công (`0 Stack`: `0.6s / 1.2s / 1.8s`; có sẵn `3 Stack`: `0.3s / 0.6s / 0.9s`) và thời gian hồi chiêu (`1.0s / 2.5s / 6.0s`) anh thấy vừa tay chưa ạ?
2. Tầm bay & độ rộng 3 tầng Kiếm Khí (`T1: 15b, rộng 2.6b` · `T2: 22b, rộng 4.2b` · `T3: 36b, rộng 6.8b`) có cần nới/thu thêm không ạ?
3. Phần **Song Ảnh Tầng 3** của Stage III (+35% sát thương, bay nối đuôi sau `0.20s`) và mức buff **Warden Dragon** (`0.24F` eHP, `36 AD`, `13 Sonic`, `14 Armor`) anh có muốn chỉnh nhẹ con số nào không?
