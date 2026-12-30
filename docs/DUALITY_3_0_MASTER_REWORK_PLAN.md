# Duality v3.0.0 — Full Audit Report & Master Rework Plan

> **Ngày lập:** 2026-12-30  
> **Trạng thái:** **PLAN ONLY — CHƯA CODE** (đã hoàn tất kiểm định read-only toàn bộ 232 items, 164 công thức, 41 GLMs, 5 loot tables, 23 vũ khí / 24 dạng, 39 Artifacts, 30 Relics, 36 Elemental Reactions, 6 Hazards, 9 Chains, Warden Dragon & Mob Rarity).  
> **Mục tiêu:** Đưa toàn bộ bản mod Duality lên chuẩn **v3.0.0 AAA** — không còn bug ẩn, không còn item chết/vô dụng, không còn vũ khí hay phụ kiện hời hợt, phản ứng nguyên tố gọn nhẹ chiến thuật, tỷ lệ quái tự nhiên hợp lý, và **Eclipse Blade** trở thành **vũ khí võ học trấn phái (*Where Winds Meet* style) để chinh phục Warden Dragon**.

---

## Mục Lục
1. [Phần A — Tổng Hợp Kết Quả Verify & 25 Lỗi Nghiêm Trọng Đã Phát Hiện](#phần-a--tổng-hợp-kết-quả-verify--25-lỗi-nghiêm-trọng-đã-phát-hiện)
2. [Pillar 1 — Eclipse Blade: "Nhật Nguyệt Kiếm Pháp" & Vũ Khí Trấn Phái Sát Long](#pillar-1--eclipse-blade-nhật-nguyệt-kiếm-pháp--vũ-khí-trấn-phái-sát-long)
3. [Pillar 2 — Warden Dragon: Sửa Khung Boss & Làm Lại Toàn Bộ Phần Thưởng](#pillar-2--warden-dragon-sửa-khung-boss--làm-lại-toàn-bộ-phần-thưởng)
4. [Pillar 3 — Tỷ Lệ Tier Quái Tự Nhiên (Mob Rarity Spawn Rebalance)](#pillar-3--tỷ-lệ-tier-quái-tự-nhiên-mob-rarity-spawn-rebalance)
5. [Pillar 4 — Toàn Bộ 232 Items: Sửa Công Thức, Xóa Item Chết, Lộ Trình Nâng Cấp & Item Mới](#pillar-4--toàn-bộ-232-items-sửa-công-thức-xóa-item-chết-lộ-trình-nâng-cấp--item-mới)
6. [Pillar 5 — Elemental Reactions: Sửa 10 Bug & Nerf Thời Lượng / Sát Thương](#pillar-5--elemental-reactions-sửa-10-bug--nerf-thời-lượng--sát-thương)
7. [Pillar 6 — Làm Lại Toàn Bộ Vũ Khí Còn Lại (Gameplay, Active Skill, Texture, 3D Model, Animation, VFX/SFX)](#pillar-6--làm-lại-toàn-bộ-vũ-khí-còn-lại-gameplay-active-skill-texture-3d-model-animation-vfxsfx)
8. [Pillar 7 — Làm Lại Toàn Bộ 39 Artifacts & 30 Relics (Bugfix, Upgrade Ladder, Resonance, VFX/SFX)](#pillar-7--làm-lại-toàn-bộ-39-artifacts--30-relics-bugfix-upgrade-ladder-resonance-vfxsfx)
9. [Lộ Trình Triển Khai & Kiểm Chứng (7 Phases)](#lộ-trình-triển-khai--kiểm-chứng-7-phases)

---

## Phần A — Tổng Hợp Kết Quả Verify & 25 Lỗi Nghiêm Trọng Đã Phát Hiện

Trước khi thiết kế, toàn bộ codebase (`E:\project\Duality\forge-1.20.1-47.4.22-mdk`) đã được verify trực tiếp bằng 5 đợt audit độc lập. Dưới đây là **25 lỗi thật sự đang tồn tại trong bản build hiện tại** (được xác minh tới tận file và dòng code):

### Nhóm 1 — Vũ Khí (8 lỗi lớn)
1. **6/9 Primordial Tridents bị vanilla i-frames nuốt 100% sát thương proc** (`Water/Earth/Lightning/Ice/Light/DarknessTridentAspectBehavior.java`): gọi `target.hurt(indirectMagic, 0.5..6.0f)` ngay sau cú đánh `8.0–9.0` dmg mà **không dùng `DualityDamageTypes.through(...)`** → `hurt()` trả về `false` **100% thời gian** (0 dmg, 0 hạt, 0 âm thanh nhưng vẫn mất stack Rime và dính cooldown!).
2. **`fire_trident` (Emberheart) trống rỗng cơ chế phụ** (`FireTridentAspectBehavior.java`, chỉ 33 dòng): chỉ gắn `FIRE` I, không có nội tại/proc thứ hai như 8 đinh ba còn lại.
3. **`Stormchain` bị nuốt dmg mục tiêu chính & có asset chết 100%** (`StormchainItem.java:185-199, 246`): `node.hurt(bolt, 12.0f)` trên `link == 0` thiếu `through(...)` nên mất `7+` dmg (hoặc `0` dmg nếu crit/Sharpness); đồng thời reset charge về `0` ngay lập tức khi đạt `100` → khiến `stormchain_overload.png`, `stormchain_overload.json`, predicate `duality:overload` và `isFoil()` **không bao giờ kích hoạt được**.
4. **`Everguard` & `Voidforged Aegis` bị xóa sạch stack ngay lập tức nếu không đeo `The Call of God`** (`EverguardEvents.java:178`, `VoidforgedAegisEvents.java:77`): gọi `CombatState.inCombat(player)` nhưng `lastCombatTime` chỉ được ghi khi `data.hasRelicEquipped() == true` (`DualityCapability.java:275,470`). Kể cả khi **có** relic, đỡ khiên thường (`ShieldBlockEvent`) không cập nhật `lastCombatTime` → `Void Ward` bị xóa sạch sau **1 tick**!
5. **`Godslayer's Pride` (MYTHIC) bị mất enchant glint & biến thành "gậy cầm tay trái"** (`GodslayersPrideItem.java:207`, `GodslayersPrideEvents.java`): `isFoil` quên `|| super.isFoil(stack)`, có **0 VFX/SFX đánh trúng**, **0 active skill**, DPS tối đa chỉ `17.6` (thua cả 7 vũ khí Legendary) nhưng lại kích hoạt bonus khi cầm ở **off-hand**.
6. **`Thunderheart` lệch pha VFX 9 ticks** (`ThunderheartEvents.java:91`): sát thương nổ ngay tick 0 nhưng hiệu ứng nén/nổ lại phát 9 tick (0.45s) sau trên không khí trống rỗng; thiếu âm thanh khi đầy năng lượng; code & lang ghi nhầm "Light" dù gắn `LIGHTNING`.
7. **`Aethernox Bow` ghi đè dấu trong multiplayer** (`AethernoxBowItem.java:1087`): chỉ lưu 1 `KEY_OWNER` UUID trên quái nên người chơi B bắn sẽ xóa sạch dấu của người chơi A; `onEquilibrium` gắn dấu nhưng không gắn `GLOWING`/`DARKNESS`; chưa có khác biệt hình ảnh qua Stage 1/2/3.
8. **`Secret Saber` (Z/ZX) chém trúng dân làng/đồng minh & thiếu tín hiệu Counter Edge** (`SaberCombatEvents.java:395`): `applyPlasmaCleave` thiếu `WeaponTargeting.isHostile`; `Counter Edge` có **0 VFX/SFX/HUD** cho cửa sổ 1.2s; trạng thái lưu trong `HashMap` không bền vững qua restart.

### Nhóm 2 — Elemental Reactions (10 lỗi lớn)
9. **`Magnetize` làm chậm VĨNH VIỄN (`REACTION_SLOW_UUID`)** (`ReactionEffectExecutor.java:102-112`): thêm attribute modifier `-30%` tốc chạy nhưng **bỏ qua tham số `40` ticks và không bao giờ gỡ ra ở bất kỳ đâu trong codebase**.
10. **3 phản ứng hỗ trợ bị đảo phe (buff/hồi máu QUÁI, gây sát thương ĐỒNG MINH!)**: `SanctumReaction` (`+4 Armor` 10s + `2.0` dmg lên `target`), `VerdanceReaction` (`+5 HP` hồi máu + `2.0` dmg → **lãi +3 HP cho quái**!), `PurifyReaction` (giải debuff cho đồng minh nhưng vẫn gây **`3.5` sát thương phép vào đồng minh**!).
11. **Toàn bộ 36 đòn trực tiếp của phản ứng bỏ qua Kháng nguyên tố, Điểm yếu, Giáp nguyên tố & Wind RES Down** (`ReactionEffectExecutor.java:60-66`): truyền `sourceElement = null` nên tra bảng kháng bằng ID phản ứng (`duality:firestorm`) thay vì ID nguyên tố (`duality:fire`).
12. **4/9 Chain Reactions tự hủy DoT ngay tick 1** (`BuiltInChainRegistrar.java` + `ReactionStateManager.java:630,653`): `firestorm/overcharge/magma → burning` và `storm_cell → electro_charged` kích hoạt bằng context giả không có aura `Nature`/`Water` → DoT bị tắt ngay sau 1 tick, chỉ còn burst miễn phí; `radiant_gale → aurora` mất tác dụng refresh Light.
13. **Knockback cố định hướng `(-X, -Z)`** (`ReactionEffectExecutor.java:119`, `OverchargeReaction.java:52`): `target.knockback(str, 0.5, 0.5)` luôn hất quái về 1 hướng cố định trên bản đồ bất kể vị trí người đánh.
14. **Physical Shatter phá hỏng đòn đánh mạnh & bỏ qua hệ số boss** (`ReactionStateManager.java:744-782`): đánh thường vào quái bị `Frozen` sẽ **hủy đòn đánh của người chơi** và thay bằng `5.0` sát thương cố định (làm yếu mọi vũ khí >5 dmg!).
15. **Lệch cấu hình JSON vs Java & config chết**: `magma.json` / `melt.json` ghi `removeSecondary: false` nhưng Java vẫn tiêu thụ Fire; `ElementConfig.freezeDuration` (`60t`) và `slowAmount` (`-0.30`) hoàn toàn không được dùng (`FrozenReaction` hardcode `100t / 5.0s` trên cooldown `20t / 1.0s` → permastun!).
16. **Nhân đôi giảm hồi máu & lỗi icon Jump Boost âm**: `ElementStatusCombatHandler` (Darkness `-50%`) nhân thêm với `ReactionStateManager` (Blight `-40%`) thành `-70%`; `Mudslide` gắn `MobEffects.JUMP` bậc `-5` gây lỗi hiển thị buff dương.

### Nhóm 3 — Artifacts & Relics (4 lỗi lớn)
17. **`dragon_essence` & `origin_fragment` rò rỉ `+30% ATTACK_DAMAGE` vĩnh viễn** (`EquipmentEffectEngine.java:113-125`): `forEachContribution()` cộng mọi attribute mà **bỏ qua `effect.conditions()`**, nên bonus chỉ dành cho khi vừa hạ quái lại cộng thẳng vĩnh viễn vào cận chiến.
18. **`origin_fragment` điều kiện `<30% HP` khi `KILL` luôn đúng 100%** (`ArtifactEffectRegistry.java:733-741`): trên `LivingDeathEvent`, máu quái đã bằng `0 < 30%`, trùng y hệt `dragon_essence`.
19. **Mọi buff/debuff từ `MobEffectApplyType` ẩn luôn icon HUD** (`MobEffectApplyType.java:61-68`): truyền `visible=false` cho cả `showIcon`, khiến người chơi không thấy Speed/Resistance/Strength hay lời nguyền Slowness V của `warrior_oath`.
20. **`void_heart` & `relic_of_blood` hồi `1.5 HP` với 0 cooldown trên mọi hit** (kể cả DoT/multi-hit); đồng thời 6 nhẫn/dây chuyền/bùa thiếu tag Curios slot tương ứng, `ArtifactManager` & `ArtifactEvents` là code chết 100%, và chỉ 4/13 loại hiệu ứng có VFX/SFX.

### Nhóm 4 — Warden Dragon, Mob Rarity & Items/Recipes (5 lỗi lớn)
21. **Warden Dragon chưa đăng ký vào `ThreatRegistry` & `BossManager`**: `ThreatAPI.getTier(wardenDragon)` trả về **`COMMON`**, `BossAPI.bindEncounter` là no-op, `bosses/warden_dragon.json` & `warden_dragon_bestiary` không kích hoạt, **0 Advancement**, và **0 vật phẩm rơi độc quyền** (mọi món kể cả `warden_heart` đều kiếm chỗ khác được!).
22. **Tỷ lệ quái tier cao ngoài tự nhiên quá dày & thiếu bảo vệ**: `Epic 5%`, `Legendary 1.2%` (~4–7 con/giờ), `Godlike 0.12%` (~1 con mỗi 1.5–2.5 giờ, gọi World Event 128 block và rơi `2.5–2.8` relic cuối game ngay tại spawn `(0,0)` hoặc từ mob spawner / `Skeletal Siege`!).
23. **5 vật phẩm chết / không thể lấy được**: `dawnblade_sigil` & `dusk_fletching` (rơi liên tục từ Hidden Hunters nhưng **0 công thức, 0 công dụng**); `arbiters_fragment`, `transcendent_essence`, `memory_of_the_first` bị khóa bởi `arbiter.enabled = false` và không có công thức dùng.
24. **Nghịch lý kinh tế & công thức sai chủ đề**: `artifact_core` (`COMMON`) tốn 14 mảnh Light/Dark trong khi `relic_fragment` (`EPIC`) chỉ tốn 4 vàng + 1 mảnh netherite; `void_crystal` tốn 4 `echo_core` của Warden; `titan_core` (EPIC boss) tốn 4 đồng; `stormchain` (T2) rẻ hơn `astral_fang` (T1); `heavy_unholy_*` dùng `celestial_ingot` + `sacred_alloy`; cả 9 `*_ritual` dùng `abyssal_forge_core`; `leviathan_fang` (Light) dùng `warden_heart` (Dark); `gilded_*` bắt tốn 24 block vàng mới lên được `reinforced_iron`; `eclipse_*` armor sửa bằng `eclipse_fragment` (EPIC curio); 9 đinh ba chỉ nhận charm Basic; `sigil` rương Woodland Mansion rơi thẳng `solar_sigil`/`abyssal_sigil` vượt mặt rồng/Wither; 5 công thức dư dòng trống `"   "`.
25. **13 sprite đầu game của Artifact/Relic thiếu `"interpolate": true`** và toàn bộ 11 vũ khí Faction là sprite 2D phẳng, 0 active skill, 0 3D VFX, 0 `.ogg` riêng.

---

## Pillar 1 — Eclipse Blade: "Nhật Nguyệt Kiếm Pháp" & Vũ Khí Trấn Phái Sát Long

Giữ nguyên 3D `poly_mesh` song sắc Đen–Vàng đã hoàn thiện, làm lại **100% lối chơi** theo tinh thần võ học / vận công *Where Winds Meet*, định vị chuẩn **vũ khí huyền thoại mid-to-late game** và là **vũ khí trấn phái để hạ Warden Dragon**.

### 1.1 Chỉ Số & Nội Tại Theo Từng Cảnh Giới (3 Forge Stages)

| Thông số | Stage I — `Eclipse Blade` *(Sơ Nhập)* | Stage II — `Ascendant Eclipse` *(Nhật Kiếm Tông)* | Stage II — `Descendant Eclipse` *(Nguyệt Kiếm Tông)* | Stage III — `Eclipse Absolute` *(Âm Dương Viên Mãn)* |
|---|---|---|---|---|
| **Damage / Atk Speed** | **`10.0` / `1.8`** (`18.0` raw) | **`12.0` / `1.9`** (`22.8` raw) | **`12.0` / `1.95`** (`23.4` raw) | **`14.0` / `2.0`** (`28.0` raw, **`+15%` Crit `1.5×`**) |
| **Tầm đánh (Reach)** | `+0.5` block | `+0.75` block | `+0.5` block | **`+1.0` block** |
| **Xuyên giáp kỹ năng** | `15%` | `20%` | **`30%`** | **`35%`** |
| **Độ bền** | `2031` (Fireproof) | `2500` (Fireproof) | `2500` (Fireproof) | **Unbreakable** *(sửa ở Stage I/II bằng `eclipse_whetstone` mới)* |
| **Ước tính DPS thực chiến** | `~28–33 DPS` | `~38–44 DPS` | `~40–45 DPS` | **`~48–56 DPS`** *(trần cao nhất mod, xứng tầm endgame)* |

#### Nội tại riêng mỗi tầng (tất cả hoạt động **KHÔNG cần `The Call of God`**; đeo relic mở thêm bonus cộng hưởng):
- **Stage I — Sơ Nhập**:
  1. **Nội Tức Lưu Chuyển**: Đòn chém tích **Kiếm Ý** (`0..300` = `0..3` tầng); ngoài giao tranh tự giữ ổn định (`-25` mỗi `3s` sau `6s` không đánh).
  2. **Kình Lực Phá Giáp**: `15%` sát thương Tụ Kình / Kiếm Khí xuyên giáp (`indirectMagic`).
  3. **Hộ Thể Nhật Thực**: Đang giữ *Vận Công* giảm **`20%`** sát thương từ phía trước.
- **Stage II — `Ascendant Eclipse` (Chí Dương — Hồi Phục & Phá Giáp)**:
  1. **Dương Viêm Hộ Tâm**: *Hóa Kình* thành công hoặc tung *Tuyệt Kỹ* → hồi **`+4 HP`** bản thân + **`+3 HP`** đồng minh trong `7` block, giải `1` debuff (`Poison`/`Wither`/`Slowness`/`Weakness`).
  2. **Dương Ấn (`Solar Scorch`)**: Đòn Tụ Kình Tầng 2/3 gắn `4s` giảm **`20%` giáp** + đốt `2.5/s` Light magic.
  3. **Quang Trạch**: Ở *Nhật Thức* được **`+10%` tốc chạy** + miễn dịch `Blindness`/`Darkness`.
- **Stage II — `Descendant Eclipse` (Chí Âm — Hút Máu & Kết Liễu)**:
  1. **U Ảnh Thôn Phệ**: Hút **`10%`** sát thương cận chiến & **`18%`** sát thương Tuyệt Kỹ (tối đa `8 HP`/chiêu).
  2. **Trảm Sát Cô Lập**: Đòn Tụ Kình & thức #4 (*Hợp*) gây **`+35%` sát thương** lên mục tiêu dưới **`40%` máu** + Slowness `40%` (`3s`).
  3. **Dạ Hành**: *Hóa Kình* thành công giảm aggro cực ngắn (`0.8s`) + bước lướt lệch hông/ra sau lưng mục tiêu khi ở *Nguyệt Thức*.
- **Stage III — `Eclipse Absolute` (Âm Dương Viên Mãn — Kế thừa nhánh Stage II + 3 Tuyệt Học)**:
  1. **Song Ảnh (`Dual Echo`)**: Thức #3 (*Chuyển*) & #4 (*Hợp*) tự sinh **1 dư ảnh đối nghịch** chém lặp sau **`0.22s`** (`50%` dmg).
  2. **Thái Cực Lưu Chuyển (`Hòa Khí`)**: Đổi thế *Nhật ↔ Nguyệt* rồi tung chiêu trong `3.5s` kích hoạt *Hòa Khí* → **`+20%` tốc độ tụ lực**, giảm `0.8s` CD *Thân Pháp*, nâng Tuyệt Kỹ lên **song sắc Đen–Vàng (`+25%` dmg + cả Dương Ấn lẫn Slowness)**.
  3. **Nhật Thực Hộ Mệnh (Anti-One-Shot)**: Dưới **`35%` HP** khi nhận đòn chí tử (CD `45s`) → tự hóa kình chặn đòn, đẩy văng quái `6` block, hồi **`30%` HP** và **nạp đầy 3 tầng Kiếm Ý**!
- **Cộng hưởng khi đeo `The Call of God` (Relic Bonus)**:
  - `+15%` tốc độ Vận Công, `+20%` hồi Kiếm Ý; giữ 3 nội tại cũ (`Corrupted Edge` giảm phạt Holy từ `-25%` xuống `-10%`, giữ Unholy `+50%`; `Soul Harvest`; `Eclipse Presence`).

### 1.2 Bộ Chiêu Võ Học (*Nhật Nguyệt Kiếm Pháp*) — Chỉ 3 Thao Tác Chuẩn Minecraft
1. **Chuột Trái × 4 nhịp (≤ 1.2s/nhịp) — `Khởi → Thừa → Chuyển → Hợp`**:
   - `#1 Khởi` (quét ngang, `×1.0`, `+12%` Kiếm Ý) → `#2 Thừa` (chéo lên, `×1.1`, `+18%`) → `#3 Chuyển` (đâm lướt nhẹ, `×1.2`, `+22%`) → `#4 Hợp` (xoay chữ X song sắc, **`×1.45` + vệt Kiếm Khí 5 block**, `+30%`).
2. **Chuột Phải (Nhấn nhanh `< 0.35s`) — `Hóa Kình` (Deflect / Soft Parry)**:
   - CD `0.8s` *(trúng đòn = **reset CD ngay lập tức** để parry liên hoàn được chuỗi đòn rồng!)*.
   - Triệt tiêu **`85%`** sát thương (`100%` Stage III), bật lùi quái, tiếng chuông thép + hitstop, **`+1` tầng Kiếm Ý**, mở đòn **Phản Kiếm (`×1.8`)** trong `1.5s`.
3. **Chuột Phải (Giữ) — `Vận Công / Tụ Kình` (3 tầng + `Điểm Hoàn Mỹ`)**:
   - **Tầng 1 (`0.4s`, CD `1.2s`) — `Kiếm Khí Lướt`**: lướt xuyên `5` block, chém `1.8×` dmg.
   - **Tầng 2 (`0.85s`, CD `2.0s`) — `Bán Nguyệt Kiếm Ba`**: phóng sóng kiếm khí 3D xuyên `12` block (tối đa `5` quái), `2.6×` dmg (tiêu `0.5` tầng Kiếm Ý nếu có để `+40%` rộng & dmg).
   - **Tầng 3 (`1.35s`, CD `3.5s` / Stage III `2.8s`) — `Tuyệt Kỹ`** *(thả đúng **`Điểm Hoàn Mỹ 1.30–1.55s`**: **`+35%` dmg + dư ảnh**!)*:
     - **I (`Nhật Nguyệt Trảm`)**: xoáy kép vàng-tím (`3.8×`, `~38` dmg).
     - **II-Solar (`Đại Nhật Phần Thiên`)**: cột kiếm khí rộng `6` block (`4.2×`, `~50` dmg, hồi team + Dương Ấn).
     - **II-Lunar (`U Nguyệt Đoạn Hồn`)**: lướt xuyên `12` block qua tối đa `5` quái → dừng thu kiếm → toàn bộ vết chém đồng loạt nổ tím đen (`4.5×`, `~54` dmg, hút máu).
     - **III (`Nhật Thực Quy Nguyên`)**: hạ thế → chém chia đôi không gian → **khựng `0.3s` tĩnh lặng thu kiếm** → bùng nổ **7 lớp Celestial Eclipse Burst** (`7` block, `5.2×`, `~73` dmg, xuyên giáp 35%, áp Dương Ấn + Slowness).
4. **Shift + Chuột Phải — `Thân Pháp Đổi Thế` (`Nhật ↔ Nguyệt`)**:
   - CD `2.5s` (III: `1.8s`). Lướt né `4.5` block kèm **`0.2s` i-frame**, để lại 3 tàn ảnh mờ, đổi thế *Solar ↔ Lunar* (tích *Hòa Khí*).

### 1.3 Cơ Chế Độc Quyền "Trấn Phái Tiêu Diệt Warden Dragon"
Tận dụng trực tiếp kiến trúc sẵn có trong `WardenDragonEntity`, `WardenDragonImpact`, `WardenDragonTimings` (bao gồm animation **`WD_HIT_STAGGER` 48 ticks đang có sẵn nhưng chưa được dùng!**):
1. **`Trảm Thanh Ba` (Sonic Bisect)**: Canh *Hóa Kình* đúng khung `IMPACT` (`tick 42`) hoặc `SECONDARY_IMPACT` (`tick 56`) của **`WD_SONIC_ROAR`** (vốn xuyên khiên vanilla `#bypasses_shield`) sẽ **chém đôi sóng âm**, giảm `85–100%` sát thương & xóa hất văng, nạp ngay **`+1.5` tầng Kiếm Ý**, và **phản ngược 1 lưỡi liềm Nhật Thực bay thẳng vào mõm rồng** (gây dmg + poise lớn)!
2. **`Phá Khí Liên Hoàn` (Melee Chain Interrupt)**: *Hóa Kình* trúng các đòn cận chiến (`CLAW_L/R`, `BITE`, `TAIL_SWEEP`, `DASH`, `STONE_GRAB`) sẽ **ngắt chuỗi follow-up** (`brain.clearPendingFollowUp()`) và tích mạnh điểm **Resonance Poise**.
3. **`Phá Vỏ Sculk` (Resonance Poise Break → `WD_HIT_STAGGER`)**: Thêm thanh `sonicPoise` (`0..100`) trên `WardenDragonEntity` (và vanilla `Warden`). Đòn *Hóa Kình*, *Điểm Hoàn Mỹ*, *Song Ảnh* và *Tuyệt Kỹ* của Eclipse Blade gây sát thương Poise đặc hiệu; khi đầy `100` → kích hoạt **`Resonance Shatter`**:
   - Ép rồng vào animation **`WD_HIT_STAGGER` (48 ticks / 2.4s)** (kèm tiếng vỡ tinh thể sculk + vòng sóng vàng-tím).
   - Nứt giáp ngoài của rồng trong **`4.5s`**: hệ số nhận sát thương tăng từ **`0.30F → 0.65F`** (gấp >2.1×, mở cửa sổ xả damage mà vẫn tôn trọng `0.15F` của `PHASE_TRANSITION`).
4. **`Hấp Thụ Long Tức` (Sculk Resonance)**: Lướt né hoặc *Hóa Kình* trong vùng `ELEMENTAL_BREATH` / `ELEMENTAL_POUND` sẽ **chuyển hóa aura `DARKNESS`** trên người chơi thành **`+35%` Kiếm Ý** + buff **`Sát Long (+20% dmg lên Sculk/Abyssal Bosses trong 5s)`**.

### 1.4 VFX, SFX & HUD Tối Giản Cho Eclipse Blade
- **VFX mới (`EclipseMartialVfxRenderer` + `EclipseBurstVfxRenderer` 7 lớp)**: vòng tụ khí co dần dưới chân qua 3 tầng + nhẫn sao trắng đúng *Điểm Hoàn Mỹ*, vệt chém cong 4 thức theo góc vung thật, tia lửa kim loại *Hóa Kình*, 3 tàn ảnh *Thân Pháp*, sóng `Bán Nguyệt Ba` 3D, vết rạch thu kiếm `0.3s` trước khi bung 7 lớp.
- **6 file `.ogg` mới (`tools/audio/generate_eclipse_martial_sfx.py`)**: `eclipse_qi_charge.ogg`, `eclipse_perfect_ping.ogg`, `eclipse_parry.ogg`, `eclipse_dash.ogg`, `eclipse_wave.ogg`, `eclipse_sheathe_pop.ogg`.
- **HUD siêu gọn**: thay dãy 5 dấu ấn góc phải bằng **3 chấm/cung Kiếm Ý mỏng** sát dưới tâm ngắm (chỉ hiện khi cầm Eclipse Blade và đang có Kiếm Ý / vận công; màu Vàng/Tím/Song sắc theo thế).

---

## Pillar 2 — Warden Dragon: Sửa Khung Boss & Làm Lại Toàn Bộ Phần Thưởng

### 2.1 Sửa Kết Nối Hệ Thống Boss & Codex (đang bị đứt gãy)
- Đăng ký `ThreatRegistry.register(WardenDragonEntity.class, ThreatTier.GODLIKE)` (`ThreatRegistry.java`) — sửa lỗi trả về `COMMON`.
- Tạo `WardenDragonBossHandler` liên kết `BossManager.spawn(...)` & `BossRegistry` với `data/duality/content/bosses/warden_dragon.json` để kích hoạt đầy đủ: nhạc boss, thoại chuyển phase, `ProgressionManager` boss-kill tracking, cột ánh sáng loot beam, và mở khóa đúng `warden_dragon_bestiary` + `warden_dragon_chronicle_first_kill`.
- Thêm **3 Advancements mới** (`data/duality/advancements/`):
  1. `enter_warden_depths` (*"Into the Resonant Abyss"* — bước vào Warden Depths)
  2. `slay_cathedral_warden` (*"Silencer of the Nave"* — hạ Cathedral Warden)
  3. `slay_warden_dragon` (*"Sovereign's Fall"* — tiêu diệt Warden Dragon, thưởng XP + mở khóa công thức cuối)

### 2.2 Phần Thưởng Xứng Tầm Endgame (Độc Quyền Boss!)
| Hạng mục | Hiện tại (yếu & trùng lặp) | Thiết kế v3.0.0 |
|---|---|---|
| **XP Drop** | `500` XP | **`2,500` XP** (cấp bậc Endgame Boss) |
| **Drop 100% độc quyền #1** | `warden_heart` (EPIC, rơi cả từ Warden thường 15%!) | **`duality:sovereign_echo_heart` ×1–2** *(MYTHIC, **chỉ rơi từ Warden Dragon**)* — nguyên liệu bắt buộc để rèn **Eclipse Blade Stage III (`Absolute`)**, **Aethernox Bow Stage III (`Eternal`)**, và **Awakened Mythic Relics**! |
| **Drop 100% độc quyền #2** | Không có | **`duality:sovereign_scale` ×3–5** *(EPIC, **chỉ rơi từ Warden Dragon**)* — dùng để **Awaken 9 Primordial Tridents**, **Ascend Faction Weapons**, và chế tạo **`eclipse_whetstone`** (đá mài sửa Eclipse Armor & Legendaries)! |
| **Relic độc quyền Boss** | Không có (dùng chung pool Godlike zombie!) | **`duality:sovereign_resonance_relic`** *(MYTHIC Relic — 100% lần diệt đầu tiên, 35% các lần sau)*: `+12%` Universal dmg, giảm `25%` sát thương Sonic/Boss AoE, tự phát sóng âm đẩy lùi + `+8 Absorption` khi dưới `40%` HP (CD `35s`). |
| **Trophy / Danh hiệu** | Không có | **`duality:warden_dragon_trophy`** *(vật phẩm kỷ niệm/curio trang trí hào quang sculk)* + danh hiệu Chronicle `"Sovereign Slayer"`. |
| **Pool 2–4 còn lại (`warden_dragon.json`)** | Trùng đồ zombie/rương thường | Giữ `warden_heart` (bonus 50%), `duality_fragment` ×2–3, `abyssal_forge_core` ×1–2, `abyssal_ingot` ×2–4, `origin_fragment` (35%), `eclipse_smithing_template` (25%) — bỏ các đồ dễ craft như `void_crystal`. |
| **Rương Boss Dais (`chests/warden_depths/boss.json`)** | Giữ các khóa test bắt buộc | Giữ đủ invariant của `WardenDepthsLootEconomyTest` (`corrupted_essence`, `abyssal_memory`, `ancient_memory`, `echo_shard`, `netherite_ingot`, `relic_of_shadows`, `relic_of_void`), bổ sung `sovereign_scale` ×1–2, `duality_catalyst` ×1–2, `eclipse_whetstone` ×1–2. |

---

## Pillar 3 — Tỷ Lệ Tier Quái Tự Nhiên (Mob Rarity Spawn Rebalance)

### 3.1 Giảm Mạnh Tỷ Lệ Bậc Cao Ngoài Tự Nhiên (`DualityConfig` & `MobRarity`)
| Tier | Hiện tại (%) | Tỷ lệ cũ (1 trong N) | **v3.0.0 Base Overworld (%)** | **Tỷ lệ mới (1 trong N)** | Giảm độ phổ biến |
|---|---:|---:|---:|---:|---:|
| **Common** | `59.68%` | 1 / 1.68 | **`78.00%`** | 1 / 1.28 | Tăng cơ bản |
| **Uncommon** | `24.00%` | 1 / 4.17 | **`15.00%`** | 1 / 6.67 | Hiếm hơn `1.6×` |
| **Rare** | `10.00%` | 1 / 10.0 | **`5.20%`** | 1 / 19.2 | Hiếm hơn **`1.9×`** |
| **Epic** | `5.00%` | 1 / 20.0 | **`1.55%`** | 1 / 64.5 | Hiếm hơn **`3.2×`** |
| **Legendary** | `1.20%` | 1 / 83.3 | **`0.23%`** | 1 / 435 | Hiếm hơn **`5.2×`** |
| **Godlike** | `0.12%` | 1 / 833 | **`0.02%`** | 1 / 5,000 | Hiếm hơn **`6.0×`** |

*(Ước tính khi khám phá 1 giờ ~400 quái gần khu vực cơ bản: ~20 Rare, ~6 Epic, **~0.9 Legendary** [~1 con/giờ], **~0.08 Godlike** [~1 con mỗi 12.5 giờ] — gặp là thấy sự kiện thật sự!)*

### 3.2 Scaling Theo Khoảng Cách, Chiều Không Gian, Sự Kiện & Chống Farm Lỗi
1. **Khoảng cách từ Spawn `(0, 0)`**:
   - `0 – 500` block (**Vùng An Toàn Tân Thủ**): **Godlike = `0%` (khóa hoàn toàn)**, Legendary `×0.2` (`~0.046%`), Epic `×0.45` (`~0.70%`).
   - `500 – 2,000` block: `1.0×` bảng gốc.
   - `2,000 – 5,000` block: Rare+ `×1.35`, Legendary/Godlike `×1.5`.
   - `5,000+` block (Biên giới sâu, trần cố định): Rare+ `×1.75`, Legendary/Godlike `×2.2` (`Legendary ~0.50%`, `Godlike ~0.044%`).
2. **Theo Dimension & Độ Sâu**:
   - Overworld mặt đất (`Y ≥ 0`): `1.0×` | Deepslate (`Y < 0`): Epic+ `×1.25`.
   - **Nether**: Epic+ `×1.45`, Legendary/Godlike `×1.6`.
   - **The End**: Epic+ `×1.9`, Legendary/Godlike `×2.4`.
3. **World Events (`Blood Moon` / `Eclipse` / `Corruption Storm`)**: Epic+ `×1.4`, Legendary `×1.5`, **không nhân Godlike**.
4. **Khóa Chống Farm Lỗi (`MobRarityEvents.java`)**:
   - `MobSpawnType.SPAWNER`: **khóa trần tại `RARE`** (không bao giờ ra Epic/Legendary/Godlike từ lồng spawner!).
   - `MobSpawnType.EVENT` (wave sự kiện như `skeletal_siege`): **khóa trần tại `LEGENDARY` (`×0.25`)**, **chặn `GODLIKE`** để tránh chuỗi vòng lặp `godlike_arrival` 128 block.
5. **Cân Bằng Drop Rarity (`MobRarityLoot.java`)**:
   - `LEGENDARY`: `1` drop đảm bảo + `1` roll phụ `35%–50%` (thay vì 2 roll phụ 45–60%).
   - `GODLIKE`: `1` drop đảm bảo + `1` roll phụ `45%–60%` (thay vì 3 roll phụ 50–60%) — và **loại bỏ drop độc quyền của Boss (`warden_dragon`, `ender_dragon`, `wither`)** khỏi pool zombie Godlike.

---

## Pillar 4 — Toàn Bộ 232 Items: Sửa Công Thức, Xóa Item Chết, Lộ Trình Nâng Cấp & Item Mới

### 4.1 Đề Xuất 8 Item Mới Cho Pipeline (Tất Cả Đều Có Texture `32×32` Animated `.mcmeta` Riêng!)
Không thêm rác — chỉ thêm **8 vật phẩm xương sống** để khép kín mọi lỗ hổng nâng cấp & cân bằng chủ đề:

| # | Item ID mới (`duality:*`) | Loại / Rarity | Nguồn nhận | Công dụng cốt lõi trong Pipeline | Asset & Animation |
|---|---|---|---|---|---|
| 1 | `sovereign_echo_heart` | Boss Core (`MYTHIC`) | **100% Warden Dragon** (1–2×) | Rèn **Eclipse Blade III (`Absolute`)**, **Aethernox Bow III (`Eternal`)**, **Sovereign Resonance Relic**, MYTHIC Relic Awakening | `32×256` (8f, tim sculk phát nhịp xanh-tím-vàng, `interpolate: true`) |
| 2 | `sovereign_scale` | Boss Material (`EPIC`) | **100% Warden Dragon** (3–5×) + Boss Vault | **Awaken 9 Primordial Tridents**, **Ascend Faction Weapons**, chế `eclipse_whetstone` | `32×192` (6f, vảy rồng sculk ánh kim, `interpolate: true`) |
| 3 | `sovereign_resonance_relic` | Boss Relic (`MYTHIC`) | **Warden Dragon** (100% first kill / 35% repeat) | Relic độc quyền Boss: `+12%` universal dmg, `-25%` sonic/boss AoE, sóng đẩy + Absorption `<40%` HP | `32×256` (8f, vầng nhật thực sculk xoay) + 3D orbit halo |
| 4 | `warden_dragon_trophy` | Boss Trophy (`MYTHIC`) | **Warden Dragon** (100% first kill) | Curio/vật phẩm vinh danh: `+5%` XP + hào quang sculk nhẹ + bằng chứng diệt rồng | `32×192` (6f, đầu rồng tinh thể) |
| 5 | `abyssal_ingot` | Dark Metal (`RARE`) | Craft (`2× void_shard + 2× netherite_scrap + 2× corrupted_essence + 2× iron_ingot` → 2×) + Warden Depths `deep`/`rare` | **Kim loại Bóng Tối đối xứng với `celestial_ingot`**: dùng cho **`heavy_unholy_*` armor**, vũ khí Dark, `abyssal_ritual` (xóa lỗi dùng `celestial_ingot` cho đồ Unholy!) | `32×192` (6f, thỏi hắc kim mạch tím, `interpolate: true`) |
| 6 | `astral_prism` | Light Catalyst (`RARE`) | Craft (`2× radiant_crystal + 2× solar_essence + 1× amethyst_shard` → 2×) + End City / Warden Depths `deep` | **Xúc tác Ánh Sáng đối xứng với `abyssal_forge_core`**: dùng cho **`solar_ritual`**, `verdant_ritual`, vũ khí Light & Light Relic Awakening | `32×192` (6f, lăng kính vàng-trắng lấp lánh, `interpolate: true`) |
| 7 | `eclipse_whetstone` | Repair Catalyst (`RARE`) | Craft (`2× greater_essence + 1× sovereign_scale` hoặc `2× light_piece + 2× dark_piece + 1× diamond`) | **Nguyên liệu sửa chữa cho Eclipse Armor & vũ khí Legendary** (thay lỗi bắt lấy EPIC Curio `eclipse_fragment` đi sửa giáp!) | `32×128` (4f, đá mài song sắc vàng-tím) |
| 8 | `duality_catalyst` | Upgrade Catalyst (`EPIC`) | Craft (`1× artifact_core + 1× relic_fragment + 1× prismatic_gem`) + Warden Depths `rare`/`boss` + Legendary mob drop | **Xúc tác nâng cấp thống nhất** cho lộ trình **Artifact T1 → T2 → T3 → Relic** và **Awakened Weapons** (giữ nguyên toàn bộ NBT/enchant) | `32×256` (8f, lõi thái cực xoay) |

### 4.2 Khôi Phục Công Dụng Cho Toàn Bộ 5 Item Chết / Mồ Côi
| Item chết hiện tại | Công dụng mới rõ ràng trong v3.0.0 |
|---|---|
| `duality:dawnblade_sigil` *(Lucen)* | Nguyên liệu nâng cấp nhánh **Light Faction Weapons** (`stormchain → thunderheart`, `astral_fang → leviathan_fang`) + **Light Relic Awakening** + lựa chọn rèn **Eclipse Blade Stage II `Ascendant`** (kèm Tooltip mô tả rõ nguồn & công dụng!). |
| `duality:dusk_fletching` *(Vesper)* | Nguyên liệu bắt buộc nâng cấp **Aethernox Bow Stage 1→2 `Resonant`** (giảm phụ thuộc RNG `chrono_fragment`/`aetheric_weave`) + nâng cấp **Darkness Faction Weapons** (`umbral_edge → soulreaper`, `abyssal_cleaver → godslayers_pride`). |
| `duality:arbiters_fragment` | Nếu Arbiter tắt: rơi bổ sung 20% từ Warden Dragon / End City vault; dùng để rèn **Mythic Relic Awakening (`Colossus`/`Equinox`/`Harmony`)** + thêm Tooltip & công dụng rõ ràng. |
| `duality:transcendent_essence` | Consumable **Tẩy Tủy / Chuyển Nhánh**: uống/dùng chuột phải để **reset Soul Corruption về 0 + hồi đầy Máu/Mana**, HOẶC dùng làm xúc tác đổi nhánh Stage II của Eclipse Blade (`Ascendant ↔ Descendant`) tại Smithing Table mà không phải rèn lại từ đầu! |
| `duality:memory_of_the_first` | Giữ cốt truyện 5 câu thoại + khi đọc xong lần đầu **mở khóa vĩnh viễn +2% Universal Damage Mastery passive** (Codex Chronicle bonus), không còn vô tác dụng cơ học. |

### 4.3 Sửa Toàn Bộ 15 Công Thức Sai / Ngược Đời / Bất Hợp Lý
1. **`artifact_core` (`COMMON`) vs `relic_fragment` (`EPIC`) — Đảo lại đúng giá trị**:
   - `artifact_core`: `1× light_piece + 1× dark_piece + 2× iron_ingot + 2× gold_ingot + 1× amethyst_shard` → **`2× artifact_core`** (từ 14 mảnh → chỉ còn 1+1 mảnh, hợp lý cho 38 công thức!).
   - `relic_fragment`: `2× greater_essence + 1× netherite_scrap + 1× radiant_crystal + 1× void_shard` → `1× relic_fragment` (xứng đáng rarity `EPIC`!).
2. **`void_crystal_from_boss.json`**: giảm từ `4× echo_core` xuống `1× echo_core + 2× void_shard + 1× relic_fragment`.
3. **Nâng giá đúng tier cho 8 món EPIC/LEGENDARY quá rẻ**:
   - `titan_core` (EPIC): `1× artifact_core + 2× titanium_plate + 2× obsidian + 1× duality_catalyst` *(xóa công thức 4 đồng!)*.
   - `aether_ring` (RARE): `1× artifact_core + 2× sacred_alloy + 2× radiant_crystal` *(xóa công thức 4 sắt!)*.
   - `frost_crystal` (RARE): `1× artifact_core + 2× blue_ice + 2× prismatic_gem` *(xóa 4 packed_ice!)*.
   - `phantom_mirror` (RARE): `1× artifact_core + 2× lunar_dust + 2× tinted_glass + 1× ender_pearl`.
   - `void_heart` (EPIC): `1× shadow_fragment + 2× void_shard + 1× corrupted_core + 1× duality_catalyst`.
   - `dark_amulet` & `holy_crest` (EPIC): nâng từ redstone/quartz lên `abyssal_ingot`/`corrupted_essence` và `celestial_ingot`/`blessed_essence`.
   - `relic_of_blood`, `relic_of_aether`, `relic_of_luna`: thêm `duality_catalyst` + nguyên liệu tier cao tương xứng rarity.
4. **Xóa điểm nghẽn RNG bất khả thi**:
   - `relic_of_war` & `relic_of_harmony`: giảm từ `2× warrior_oath` / `2× origin_fragment` xuống **`1×` + `duality_catalyst` + Boss core**.
   - `chrono_fragment` & `aetheric_weave`: bổ sung vào rương End City / Warden Depths `deep` + thêm công thức chuyển hóa từ `amethyst`/`ender_pearl`/`greater_essence` (tránh bị khóa khi Rare mob hiếm hơn!).
   - `blessed_essence`: thêm vào rương `warden_depths/boss.json` + công thức tinh lọc (`1× corrupted_essence + 2× light_piece + 1× glowstone_dust → 1× blessed_essence`) để cân bằng với `corrupted_essence`.
5. **Sửa 4 nhóm công thức sai chủ đề Alignment**:
   - `heavy_unholy_{helmet,chestplate,leggings,boots}.json`: thay `celestial_ingot + sacred_alloy` bằng **`abyssal_ingot + void_shard + titanium_plate`**!
   - **9 công thức `*_ritual.json`**: phân hóa theo từng nguyên tố!
     - `solar_ritual`: `solar_sigil + astral_prism + celestial_ingot`
     - `abyssal_ritual`: `abyssal_sigil + abyssal_forge_core + abyssal_ingot`
     - `infernal_ritual`: `infernal_sigil + magma_block + blaze_rod + corrupted_essence`
     - `tidal_ritual`: `tidal_sigil + heart_of_the_sea + prismarine_crystals + astral_prism`
     - `frost_ritual`: `frost_sigil + blue_ice + prismatic_gem + titanium_plate`
     - `storm_ritual`: `storm_sigil + lightning_rod + copper_block + astral_prism`
     - `seismic_ritual`: `seismic_sigil + obsidian + titanium_plate + ancient_mechanism`
     - `verdant_ritual`: `verdant_sigil + spore_blossom + enchanted_golden_apple/golden_apple + astral_prism`
     - `tempest_ritual`: `tempest_sigil + phantom_membrane + aetheric_weave + astral_prism`
   - `leviathan_fang` (Light): thay `warden_heart` (Dark) bằng **`heart_of_the_sea + celestial_ingot + dawnblade_sigil`**.
   - `bloodfire_reaver` (Balance) & `godslayers_pride` (Dark): bỏ `ashen_cinder` 3 đất sét và bỏ `divine_core`/`light_piece` khỏi `godslayers_pride` (thay bằng `abyssal_ingot + sovereign_echo_heart + dusk_fletching + corrupted_core`).
6. **Sửa Armor Layer 1 (`gilded` / `reinforced_iron` / `reinforced_diamond`)**:
   - `reinforced_iron_*` nâng trực tiếp từ **Vanilla Iron Armor** + `4× iron_ingot + 1× artifact_core` *(không bắt tốn 24 block vàng làm `gilded` trước!)*.
   - `reinforced_diamond_*` nâng từ `reinforced_iron_*` **HOẶC** Vanilla Diamond Armor + `4× diamond + 1× titanium_plate` *(giảm mạnh từ 24 diamond blocks!)*.
   - `gilded_*` trở thành nhánh giáp **Early Light/Luck** tự chọn (dùng `4× gold_ingot + light_piece` thay vì 24 gold blocks), có thể nâng thẳng lên `celestial_*`!
   - `eclipse_*` sửa bằng **`duality:eclipse_whetstone`** (không còn ăn `eclipse_fragment`).
7. **Sửa 4 lỗi kỹ thuật công thức & loot**:
   - Thêm công thức **nhân bản `eclipse_smithing_template`** (`7× diamond + 1× crying_obsidian + 1× eclipse_smithing_template → 2×`).
   - 9 công thức `*_trident`: dùng Item Tag **`#duality:charms/<element>`** (chấp nhận mọi tier Basic → Masterwork!).
   - Gỡ `solar_sigil` và `abyssal_sigil` khỏi rương Woodland Mansion/Bastion (giữ Light/Dark Sigil sau Ender Dragon/Wither/End City/Ancient City).
   - Xóa hàng trống `"   "` thừa trong 5 công thức (`duality_codex`, `golden_gospel`, `holy_emblem`, `shadow_fragment`, `the_isolation`) và tách công thức giống nhau của `level_stone` / `wayfarers_knot`.

### 4.4 Lộ Trình Nâng Cấp Khép Kín Cho Mọi Nhóm Item
```mermaid
flowchart LR
    subgraph ARMOR["Giáp (11 Tiers)"]
        VI["Vanilla Iron/Gold"] --> RI["Reinforced Iron / Gilded"] --> RD["Reinforced Diamond"] --> RN["Reinforced Netherite"]
        RN --> L2["Celestial / Equilibrium / Unholy"] --> L3["Heavy Tier 3 (đúng hệ kim loại!)"] --> EC["Eclipse Armor (sửa bằng Whetstone)"]
    end
    subgraph FOCUS["Nguyên Tố (63 Items + 9 Tridents)"]
        CH["Charm Basic -> Masterwork"] --> SG["Element Sigil"] --> RT["Element Ritual (9 công thức riêng)"]
        CH -->|"Tag mọi tier"| TR1["Primordial Trident T1"] -->|"+ Sovereign Scale + Sigil"| TR2["Awakened Trident T2"]
    end
    subgraph GEAR["Artifacts & Relics (69 Items)"]
        SA["Starter Artifacts (COMMON)"] --> UA["Uncommon -> Rare Artifacts"] -->|"+ Duality Catalyst"| EA["Epic Artifacts / Books"] -->|"+ Boss Cores"| RL["Legendary & Mythic Relics"]
    end
    subgraph WEAPONS["Vũ Khí (23 IDs)"]
        F1["Faction T1 (Astral / Umbral / Everguard)"] -->|"+ Hunter Sigil/Fletching"| F2["Faction T2 (Stormchain / Soulreaper / Aegis)"] -->|"+ Sovereign Scale"| F3["Faction T3/MYTHIC (Thunderheart / Leviathan / Godslayer)"]
        EB1["Eclipse Blade I"] --> EB2["II Ascendant / Descendant"] -->|"+ Sovereign Echo Heart"| EB3["III Eclipse Absolute"]
    end
```

---

## Pillar 5 — Elemental Reactions: Sửa 10 Bug & Nerf Thời Lượng / Sát Thương

### 5.1 Triết Lý Mới (Theo Đúng Yêu Cầu Của Anh)
- **Tốc độ nhanh, gọn, không gây mù mắt, không spam permastun.**
- **Hầu hết phản ứng (26/36) tập trung vào DEBUFF / KHỐNG CHẾ / HỖ TRỢ chiến thuật** với sát thương `0.0 – 1.0` và thời lượng ngắn gọn **`1.25s – 3.0s`** (`25–60 ticks`).
- **CHỈ 6 phản ứng đối nghịch hiển nhiên (Obvious Opposites)** giữ vai trò **khuếch đại / bùng nổ sát thương** (nhưng vẫn cân bằng để không vượt mặt vũ khí Legendaries).

### 5.2 Sửa Toàn Bộ 10 Bug Cốt Lõi
1. **Xóa leak slow vĩnh viễn (`Magnetize`)**: chuyển `ReactionEffectExecutor.SLOW` sang `MobEffects.MOVEMENT_SLOWDOWN` có thời lượng hoặc bảng expiry trong `ReactionStateManager` gỡ `REACTION_SLOW_UUID` đúng hạn.
2. **Sửa đảo phe `Sanctum` / `Verdance` / `Purify`**: kiểm tra quan hệ phe (`target instanceof Player || WeaponTargeting.isAlly(author, target)`); **đồng minh** chỉ nhận buff/hồi máu/giải debuff (**`0` dmg**); **kẻ địch** nhận debuff ngược (`Sanctum`: giảm giáp `-2`; `Verdance`: giảm hồi máu nhẹ; `Purify`: xóa buff/làm yếu Undead & Dark `1.0` dmg, **không bao giờ hồi máu cho quái**!).
3. **Truyền đúng `ElementIds.*` vào `ReactionEffects.damage(dmg, elementId)`**: để kháng nguyên tố, điểm yếu mob, giáp và `Firestorm` shred thực sự hoạt động!
4. **Sửa 4 Chain Rules bị tự hủy tick 1** (`BuiltInChainRegistrar.java`): bỏ chain `burning`/`electro_charged` mù quáng sang các hiệu ứng **debuff thực thụ có tác dụng ngay** (VD: `overcharge → magnetize` kéo nhẹ 15%, `magma → ashen_blight` 1.5s, `storm_cell → rime_gale` 15%), và **giới hạn `Eclipse` chỉ tối đa 1 chain phụ trợ (không còn cộng dồn 16.0 dmg!)**.
5. **Sửa Knockback cố định hướng**: tính vector đẩy thực tế từ vị trí `author` (hoặc tâm hazard) → `target`.
6. **Sửa Physical Shatter**: **không hủy đòn đánh người chơi**! Khi đánh thường vào quái `Frozen`, cộng thêm sát thương vỡ băng **trên nền đòn đánh thật** (qua `LivingHurtEvent.setAmount` hoặc `DualityDamageTypes.through`) và tôn trọng `reactionMultiplier` của boss!
7. **Đồng bộ JSON & `ElementConfig`**: sửa `magma.json`/`melt.json` khớp `removeSecondary: true`; nối `freezeDuration` & `slowAmount` thật vào code; đổi `Mudslide` từ `JUMP -5` sang khóa nhảy nội bộ trong `ReactionStateManager` (hết icon buff lỗi); giới hạn tổng giảm hồi máu từ Darkness + Blight ở trần **`-50%`**.

### 5.3 Bảng Cân Bằng Lại Toàn Bộ 36 Reactions & 6 Hazards

#### Nhóm A — 6 Phản Ứng Trái Nghịch Hiển Nhiên (Obvious Opposites — Nhóm Sát Thương Chính!)
| # | Reaction | Cặp nguyên tố | Cũ (Dmg / Thời lượng) | **v3.0.0 Mới (Dmg / Mult / Thời lượng)** | Vai trò |
|---|---|---|---|---|---|
| 1 | **`duality:melt`** | `Ice + Fire` | `6.0` flat (CD 3.0s) | **`×2.0` sát thương đòn kích hoạt** *(trần +14 dmg vs boss; hoặc `5.5` burst nếu kích bằng aura)*, **0s** tồn dư, CD `2.5s` | **Signature 2× đối nghịch (Lửa + Băng)** |
| 2 | **`duality:steam`** *(Vaporize)* | `Fire + Water` | `2.5` + Cloud `2.0` (4.0s) | **`×1.65` sát thương đòn kích hoạt** *(hoặc `4.0` burst)* + làn hơi mỏng **`2.0s` (`40t`, `0` dmg, chỉ che nhẹ)**, CD `2.0s` | **1.65× đối nghịch (Lửa + Nước)** |
| 3 | **`duality:eclipse`** | `Light + Darkness` | `6.0` + 3.0s Suppress + chain tới `16.0`! | **`×1.85` / `5.5` burst** + **`1.5s` (`30t`) Elemental Suppression**, bỏ double-chain spike, CD `3.0s` | **1.85× đối nghịch (Quang + Ám)** |
| 4 | **`duality:shatter`** | `Ice + Earth` | `5.0` (hủy đòn đánh) + 1.5s debuff | Phá `Frozen` gây **`+4.5` bonus burst** *(cộng thêm, không xóa đòn đánh)* + `1.0s` Slowness I, CD `2.5s` | **Combo phá băng** |
| 5 | **`duality:overcharge`** | `Lightning + Fire` | `4.5` + `2.0` splash (KB sai hướng) | **`3.5` direct + `1.25` AoE** (KB tỏa tròn đúng hướng), **0s** tồn dư, CD `2.5s` | **Nổ phản lực nhanh** |
| 6 | **`duality:collapse`** | `Darkness + Earth` | `6.0` + 1.0s Slow | **`4.0` burst** + kéo đập xuống đất + **`0.75s` (`15t`)** Slowness I, CD `3.0s` | **Trọng lực đập đất** |

#### Nhóm B — 6 Phản Ứng DoT / Hazard Ngắn Gọn (Nerf Mạnh Dmg & Thời Lượng ≤ 2.5–3.0s)
| # | Reaction | Cặp | Cũ (Tổng Dmg / Thời lượng) | **v3.0.0 Mới (Tổng Dmg / Thời lượng)** |
|---|---|---|---|---|
| 7 | `duality:burning` | `Nature + Fire` | `10.0` (2.5 + 1.5×5s) | **`3.0`** (`0.75` + `0.75/s × 3s` = `60t`), **tiêu thụ cả 2 aura** (hết spam vô hạn) |
| 8 | `duality:electro_charged` | `Water + Lightning` | `13.0` (3.0 + 2.0×5s, 0 consume) | **`3.25`** (`1.0` + `0.75/s × 3s` = `60t`), **tiêu thụ Lightning** |
| 9 | `duality:magma` | `Earth + Fire` | `9.0` (4.0 + 5×1.0 / 5.0s) | **`3.0`** (`1.5` + `MagmaPuddle` **`2.5s / 50t`**, `3×0.5` = 1.5) |
| 10 | `duality:bloom` | `Water + Nature` | `3.0` sau `3.0s` (60t) | **`2.25`** nổ sau **`2.0s` (`40t`)**, gọn & nhanh hơn |
| 11 | `duality:storm_cell` | `Lightning + Wind` | `4.0` (2×2.0 / 4.0s) | **`2.5`** (`2×1.25` trong **`2.5s / 50t`**) + giật lùi nhẹ |
| 12 | `duality:galvanic_growth` | `Lightning + Nature` | `4.0` (2.0 + 2.0 / 3.0s) | **`2.5`** (`1.0` + `SporeBattery` `1.5` nổ sau **`2.0s / 40t`**) |

#### Nhóm C — 24 Phản Ứng Debuff / Khống Chế / Hỗ Trợ Thuần (Nerf Dmg → `0.0–1.0`, Thời Lượng → `1.25s–3.0s`)
| Nhóm | Các Reaction (`duality:*`) | Dmg cũ → **Mới** | Hiệu ứng & Thời lượng cũ → **v3.0.0 Mới** |
|---|---|---|---|
| **Hard CC** | `frozen` (`W+I`) | `0.0` → **`0.0`** | **`100t (5.0s)`** trên CD `1.0s` → **`35t (1.75s)` + CD miễn băng `60t (3.0s)`** (dùng `ElementConfig.freezeDuration`!). |
| **Chống hồi / Suy yếu** | `blight` (`D+N`), `abyssal_decay` (`D+W`), `ashen_blight` (`D+F`), `hoarfrost_curse` (`D+I`) | `12.5 / 4.0 / 4.0 / 2.0` → **`1.5 / 0.0 / 0.0 / 0.0`** | `blight`: `-30%` heal **`50t (2.5s)`** + `0.5/s × 2s`; `abyssal_decay`: `-25%` heal + `-10%` armor **`50t (2.5s)`**; `ashen_blight`: Wither I **`45t (2.25s)`**; `hoarfrost_curse`: Slowness II **`45t (2.25s)`** + Wither I **`40t (2.0s)`**. |
| **Giảm kháng / Khuếch đại** | `firestorm` (`F+Wi`), `prism` (`I+L`), `overgrowth` (`E+N`), `superconductor` (`I+Li`) | `3.0+1.5 / 0 / 0 / 4.0` → **`0.75+0.5 / 0.0 / 0.0 / 1.5`** | `firestorm`: **`-25%` Fire RES `70t (3.5s)`** (giảm từ `-40% / 10s`!); `prism`: `1.20×` hit kế trong **`60t (3.0s)`**; `overgrowth`: Root **`25t (1.25s)`** + `1.20×` Earth; `superconductor`: **`-20%` kháng vật lý/Ice `60t (3.0s)`** (không chỉ 4 dmg khô khan). |
| **Khống chế / Gom / Đẩy** | `magnetize` (`Li+E`), `mudslide` (`E+W`), `sandstorm` (`E+Wi`), `frost_spore` (`I+N`), `squall` (`W+Wi`), `umbral_maw` (`D+Wi`), `rime_gale` (`I+Wi`), `pollen_burst` (`N+Wi`) | `2.5 / 0 / 2.0 / 4.0 / 0 / 0 / 0 / 0` → **`0.5 / 0.0 / 0.0 / 1.0 / 0.0 / 0.0 / 0.0 / 0.0`** | `magnetize`: kéo + slow **`30t (1.5s)`** *(hết vĩnh viễn!)*; `mudslide`: Slowness II + khóa nhảy nội bộ **`35t (1.75s)`** (CD `2.5s`); `sandstorm`: Blindness **`30t (1.5s)`** (CD `2.75s`); `frost_spore`: vùng **`40t (2.0s)`**, `2×0.5` + Slowness I `25t` (bỏ tự re-seed Ice); `squall`/`umbral_maw`/`rime_gale`/`pollen_burst`: đẩy/hút/lan gọn `30–40t`. |
| **Hỗ trợ / Thanh tẩy / Lan Quang** | `sanctum` (`L+E`), `verdance` (`L+N`), `purify` (`L+F`), `cleanse` (`L+W`), `aurora` (`L+Li`), `radiant_gale` (`L+Wi`), `void_current` (`D+Li`) | `2.0 / 2.0 / 3.5 / 0 / 3.0+1.5 / 0 / 4.0+2.0` → **`0.0` (đồng minh) / `0.5–1.0` (địch)** | `sanctum`: đồng minh `+3 Armor` **`70t (3.5s)`** (địch `-2 Armor`); `verdance`: đồng minh hồi `+3 HP` **`60t (3.0s)`** (địch không được hồi!); `purify`: đồng minh giải debuff **`0` dmg**, địch Dark/Undead `1.0` dmg + Weakness I `35t`; `aurora`: `0.5` + lan Light `60t`; `radiant_gale`: Glowing **`50t (2.5s)`**; `void_current`: `0.5` + hút aura intensity `-1` + silence `25t`. |

---

## Pillar 6 — Làm Lại Toàn Bộ Vũ Khí Còn Lại (Gameplay, Active Skill, Texture, 3D Model, Animation, VFX/SFX)

### 6.1 Nâng Cấp Toàn Bộ 11 Vũ Khí Faction (Xóa Cảnh "Sprite Phẳng + 0 Active Skill + Trùng Lối Chơi")

| # | Vũ khí (`duality:*`) | Vai trò mới (không còn trùng lặp) | Chỉ số mới (Dmg / Spd) | **Active Skill (Chuột Phải)** | Visual, 3D / Texture & Animation | VFX / SFX |
|---|---|---|---|---|---|---|
| 1 | **`godslayers_pride`** *(MYTHIC Capstone)* | **Kiếm Thần Diệt Thần** *(khóa main-hand cho full bonus, bỏ stat-stick tay trái!)* | **`12.0 / 1.7` → `15.5 / 1.85`** (15 trophies) | **`Deicide Cleave`** (CD 6s): bổ 1 nhát lưỡi liềm đỏ-vàng tầm `9` block xuyên giáp `35%`, `+3%` dmg/trophy, sửa bug `isFoil` | **Nâng cấp lên 3D GeckoLib `GeoItem`** tiến hóa 5 hình thái theo số Trophy (hào quang + vòng vương miện vỡ) | 3D Slash Wave VFX + 2 `.ogg` riêng (`godslayer_cleave`, `godslayer_hit`) |
| 2 | **`voidforged_aegis`** *(Balance T2)* | **Khiên–Kiếm Hư Không 3D** *(sửa bug mất stack khi không có relic & đỡ thường!)* | `9.5 / 1.8` + Block/Parry | Giữ chuột phải = Đỡ + tích Void Ward (tối đa 6); **Shift+Chuột Phải = `Void Retribution Slam`** (xả 6 stack thành sóng trọng lực tím `5` block + hồi `20%` khiên) | **Nâng cấp lên 3D GeckoLib `GeoItem`** khiên-kiếm thực thụ (có pose giơ khiên & phát sáng theo số Void Ward) | 3D Gravity Dome VFX + `.ogg` `aegis_slam` |
| 3 | **`thunderheart`** *(Light T3)* | **Trọng Kiếm Lôi Đình (Đơn Mục Tiêu)** | `11.5 / 1.45` *(4 hit chắc chắn thay vì RNG 10–25)* | **Chuột Phải khi đầy 4 nạp = `Skybreaker Slam`** (CD 4s): nhảy/giáng cột sét 3D **đồng bộ ngay tick 0** (+`26` Lightning dmg + choáng `1s`), sửa tên lang `Light→Lightning` | **Nâng cấp lên 3D GeckoLib `GeoItem`** trọng kiếm lõi sét (lưỡi sáng rực khi armed + âm thanh báo đầy) | 3D Lightning Pillar VFX + `.ogg` `thunderheart_slam` |
| 4 | **`bloodfire_reaver`** *(Balance T2)* | **Huyết Hỏa Đao (Tốc Đánh Cuồng Nộ)** | `8.5 / 1.7` (ramp 3 stack → `2.2` spd, nhanh hơn cũ!) | **`Crimson Overdrive`** (CD 7s): hiến `15%` HP hiện tại để lập tức nạp 3 **Phantom Hit** + hút máu `15%` trong `4s` | **Nâng cấp lên 3D GeckoLib `GeoItem`** đao cong rực lửa huyết | 3D Crimson Phantom Slash VFX + `.ogg` `bloodfire_overdrive` |
| 5 | **`stormchain`** *(Light T2)* | **Kiếm Roi Sét (Quét Quái Đông)** *(sửa bug i-frame `link 0` & hồi sinh `stormchain_overload`!)* | `8.5 / 1.85` (đạt 100 Charge → **GIỮ trạng thái Overload**, kích sáng `stormchain_overload.png`!) | **Chuột Phải khi Overload = `Tempest Tether`** (CD 3.5s): bắn xích sét 3D nối tới `6` quái (`14` dmg dùng `through(...)` + Lightning) | Redesign `32×256` (8f smooth) + sprite `overload` hoạt động thật + nâng `Rarity.EPIC` | 3D Chain Arc VFX + `.ogg` `stormchain_arc` |
| 6 | **`astral_fang`** *(Light T1)* | **Kiếm Tinh Quang (Đột Kích Nhanh)** | `7.5 / 1.9` + Light scaling | **`Starlight Lunge`** (CD 3.5s): lướt đâm `5` block xuyên mục tiêu + nổ sao Light `1.5×` | Redesign `32×256` (8f smooth `interpolate: true`) + nâng `Rarity.EPIC` | 3D Star Thrust VFX + `.ogg` `astral_lunge` *(xóa cảnh 0 SFX!)* |
| 7 | **`leviathan_fang`** *(Light T3)* | **Thủy Long Kiếm (Sát Boss Máu Trâu)** | `9.5 / 2.0` + sửa ID `leviathan_fang` đồng nhất | **`Maelstrom Riptide`** (CD 5s): kéo quái trong `6` block + kích nổ **Deep Wound** ngay lập tức nếu mục tiêu có ≥4 stack (hiển thị vòng nước 1–5 trên quái!) | Redesign `32×256` (8f) vây thủy long phát sáng | 3D Water Vortex VFX + `.ogg` `leviathan_riptide` |
| 8 | **`umbral_edge`** *(Dark T1)* | **Ám Ảnh Đoản Kiếm (Sát Thủ Lướt Bóng)** | `8.5 / 2.0` + Umbral Strike có SFX thật | **`Phantom Blink`** (CD 4.5s): dịch chuyển tức thì ra sau lưng mục tiêu đang ngắm (tầm `8` block) + đòn đánh kế kích hoạt Umbral Strike `100%` | Redesign `32×256` (8f) lưỡi khói tím sắc | 3D Shadow Blink Ribbon + `.ogg` `umbral_blink` |
| 9 | **`soulreaper`** *(Dark T2)* | **Lưỡi Hái Đoạt Hồn (Hành Quyết Diện Rộng)** | `9.5 / 1.75` (0–10 Souls, sửa tooltip khớp code & bảo vệ Totem PvP) | **`Soul Harvest Arc`** (CD 5s): quét vòng lưỡi hái rộng `5` block; mọi quái dưới ngưỡng hành quyết (có **dấu đầu lâu tím 3D trên đầu**) lập tức bị kết liễu + hồi `4 HP`/quái | Redesign `32×256` (8f) dáng lưỡi hái rõ nét | 3D Reap Scythe Arc + Execute Halo VFX + `.ogg` `soulreaper_arc` |
| 10 | **`abyssal_cleaver`** *(Dark T2)* | **Đại Đao Phá Giáp (Phá Hủy Khu Vực)** | `10.5 / 1.45` + vòng nứt tím 5s hiện rõ trên quái | **`Sunder Wave`** (CD 6s): bổ xuống đất phóng sóng nứt `7` block gắn **Abyssal Shred (+40% dmg team trong 5s)** + Darkness lên cả hàng quái | Redesign `32×256` (8f) đại đao nứt nham tím | 3D Ground Fracture Cone VFX + `.ogg` `abyssal_sunder` |
| 11 | **`everguard`** *(Balance T1)* | **Kiếm Hộ Vệ (Hỗ Trợ Đồng Đội — tách biệt hẳn Aegis!)** *(sửa bug `CombatState` không relic!)* | `8.5 / 1.7` + Brace tự giữ trong 10s sau đòn đánh/đỡ | **`Bastion Rally`** (CD 6s): xả toàn bộ Brace tạo sóng vàng-xanh `6` block cho bản thân & đồng minh **`+2 Absorption/stack` (`+12` max)** + làm choáng nhẹ quái xung quanh | Redesign `32×256` (8f) kiếm khiên ánh ngọc | 3D Bastion Shockwave VFX + `.ogg` `everguard_rally` |

### 6.2 Làm Lại 9 Primordial Tridents (Sửa 6/9 Bug I-Frames, Buff Chỉ Số & Thêm Awakened Tier 2)
- **Sửa bắt buộc**: bọc **toàn bộ 6 proc** (`Water`, `Earth`, `Lightning`, `Ice`, `Light`, `Darkness`) trong **`DualityDamageTypes.through(...)`** để không còn bị i-frames nuốt!
- **Buff chỉ số xứng tầm Epic (và Tier 2 Awakened dùng `sovereign_scale` + `*_sigil`)**:
  - **Tier 1 (Primordial)**: `11.0` melee / `1.3` spd (`14.3` DPS), `12.0` thrown dmg, **`1,561` durability**.
  - **Tier 2 (Awakened Primordial)**: `13.0` melee / `1.4` spd (`18.2` DPS), `15.0` thrown dmg, **`2,031` durability**, Loyalty tốc độ nhanh hơn `+40%`, và mở khóa **Hiệu ứng Ném Bùng Nổ 3D**!
- **Hoàn thiện cơ chế riêng cho 3 cây đinh ba yếu nhất**:
  - **`fire_trident` (Emberheart)**: thêm cơ chế **`Molten Impale`** — mỗi phát thứ 3 hoặc ném trúng trực tiếp kích nổ vòng dung nham mini (`+5.0` Fire `through` + đốt lan `2.5` block).
  - **`light_trident` (Dawnpiercer)**: **`Verdict`** kích hoạt lên cả mục tiêu mang `LIGHT`, `DARKNESS`, hoặc `Undead` (thay vì chỉ mỗi `DARKNESS`), phóng cột sáng mini 3D!
  - **`wind_trident` (Skydancer)**: đổi knockback đẩy xa khó chịu thành **`Gale Updraft`** (nhấc nhẹ mục tiêu lên `0.45` block + đòn đánh/ném tiếp theo lên mục tiêu đang bay gây **`+35%` Air-Crit**!).
- **VFX & SFX**: thêm `TridentImpactVfxRenderer` (vòng/cột hình học `SRC_ALPHA, ONE` theo màu 9 nguyên tố khi ném trúng & kích proc) + 3 `.ogg` mới (`trident_throw`, `trident_impale`, `trident_return`).

### 6.3 Hoàn Thiện `Aethernox Bow` & `Secret Sabers (Z/ZX)`
- **Aethernox Bow**:
  - Sửa bug multiplayer `KEY_OWNER` (chuyển sang lưu mark theo từng UUID người chơi giống `WeaponStacks`).
  - `onEquilibrium` khi seed mark gắn đầy đủ `GLOWING`/`DARKNESS`.
  - **Nâng cấp hình ảnh theo 3 Stage**: giữ nguyên form dáng cây cung đẹp sẵn có, nhưng tạo **3 bộ sprite animated phân cấp rõ rệt** (`Base`, `Resonant` dây phát quang xanh-vàng, `Eternal` viền nhật thực vàng-tím + hào quang khi kéo dây full!).
- **Secret Sabers (`Z` / `ZX`)**:
  - Sửa `applyPlasmaCleave` dùng `WeaponTargeting.isHostile` (không chém dân làng/ArmorStand).
  - Lưu stack `Severed`/`Tempo` bền vững theo entity/player.
  - Thêm tín hiệu **Counter Edge** (lóe nhẫn tím + tiếng chuông thép + vạch sáng nhỏ) và **Shift + Chuột Phải** flourish (`Z`: *Phase Dash* ngắn CD 4s; `ZX`: *Void Deflect* ngắn CD 4s kích hoạt ngay Counter Edge nếu đỡ trúng đòn!).

---

## Pillar 7 — Làm Lại Toàn Bộ 39 Artifacts & 30 Relics (Bugfix, Upgrade Ladder, Resonance, VFX/SFX)

### 7.1 Sửa Toàn Bộ 4 Bug Kỹ Thuật & Lỗ Hổng Hiển Thị
1. **`EquipmentEffectEngine.forEachContribution()`**: không cộng `collectAttributes()` cho hiệu ứng có `conditions` (`dragon_essence` & `origin_fragment` hết rò rỉ `+30%` melee vĩnh viễn; chỉ cộng khi buff `dragon_ascendant` / `origin_judgement` đang kích hoạt!).
2. **`origin_fragment`**: sửa điều kiện `<30% HP` từ `KILL` sang **`ATTACK`** (`+20%` sát thương kết liễu quái dưới `35%` HP) + `KILL` boss/Elite cho `origin_judgement` (`+15%` universal `8s`), tách biệt hoàn toàn với `dragon_essence`.
3. **`MobEffectApplyType.java`**: mặc định **`showIcon = true`** (vẫn giữ `particles = false` cho gọn) để người chơi thấy rõ mọi buff/curse của Artifact/Relic trên HUD!
4. **Cooldown chống bất tử & dọn code chết**: thêm CD `35t` (1.75s) cho `void_heart` và `30t` (1.5s) cho `relic_of_blood`; xóa hoặc nối lại `ArtifactManager`/`ArtifactEvents`; thêm 6 item thiếu vào đúng Curios slot tags (`aether_ring`, `shadow_band` → `duality_ring`; `chrono_pendant`, `dark_amulet` → `duality_necklace`; `celestial_charm`, `abyssal_talisman` → `duality_charm`); hiển thị đủ mọi slot hợp lệ trên tooltip.

### 7.2 Rework Toàn Bộ Nhóm Artifact/Relic Yếu, Bị Downgrade Hoặc Trùng Lặp
| Item | Vấn đề hiện tại | Thiết kế mới v3.0.0 |
|---|---|---|
| **`saint_halo`** *(EPIC)* | 0 hiệu ứng dương, chỉ có lời nguyền | Thêm **Martyr's Halo** (CD `25s`): khi nhận đòn mất >`25%` max HP, giảm `50%` đòn đó + tỏa sóng hồi `+4 HP` cho đồng minh (giữ curse giảm nhẹ Light `4s` sau khi kích hoạt). |
| **`warrior_oath`** *(EPIC)* | 0 hiệu ứng dương, tự gắn Slowness V | Thêm **Last Stand**: dưới `40%` HP nhận **`+30%` sát thương cận chiến & `+15%` hút máu** (bù đắp Slowness II — đúng chất chiến binh tử chiến!). |
| **`relic_of_aether`** *(LEGENDARY)* | Yếu hơn `celestial_charm` (RARE) | Passive **`+15%` Max Mana** + `SKILL_CAST` hoàn **`12%` Mana đã dùng** + giảm `10%` hồi chiêu Charm/Sigil (CD `2s`). |
| **`relic_of_peace`** *(EPIC)* | Craft từ `holy_crest` bị mất `-15%` DR | Giữ nguyên `-12%` dmg taken thụ động + dưới `40%` HP bung vòng **Sanctuary** (`+6 Absorption` + đẩy lùi quái, CD `15s`). |
| **`relic_of_harmony`** *(MYTHIC)* | Tốn 2 `origin_fragment`, chỉ cho 3s `-15%` DR | Đổi công thức còn 1 `origin_fragment` + `duality_catalyst`; hiệu ứng **Alternating Harmony**: xen kẽ kỹ năng/đòn đánh Light & Dark duy trì **`+18%` Universal dmg + `-18%` dmg taken** (`5s`, làm mới mượt). |
| **`colossus`** *(MYTHIC)* | 0 passive dmg, 10 hit quá chậm | Thêm **`+6 HP` (`+3` tim) + `+4 Armor`** thụ động; giảm ngưỡng từ `10 → 6` hit; nổ địa chấn **`12 + 12% maxHP`** + hất tung nhẹ (CD `6s`). |
| **`aether_ring` / `phantom_mirror`** | Balanced nhưng cho dmg đơn cực Light/Dark | Đổi sang bonus **Universal / Utility** (`aether_ring`: `+6%` Universal + giảm `15%` tiêu hao Mana; `phantom_mirror`: `+6%` Universal + `15%` né đòn/phản ảnh tốc độ). |
| **`relic_of_sol`** *(LEGENDARY)* | Trùng `1.25×` Undead với RARE `sunfire_emblem` | Nâng lên **`1.40×` vs Undead/Dark** + đòn chí mạng/kỹ năng đốt `Solar Flare` (`+4` Light magic, CD `3s`). |
| **`relic_of_storms`** *(EPIC)* | Lore ghi Sét nhưng gắn Wind | Gắn **`WIND` + `20%` giật sét mini (`2.5` Lightning)** → tự có cơ hội kích `Storm Cell`! |
| **Các món trùng Slow/Weakness/Speed** | 4 món trùng Slowness, 4 trùng Weakness, 6 trùng Speed | Phân hóa rõ: `sextons_file` (xuyên giáp `+10%`), `abyssal_talisman` (tăng thời lượng debuff `+25%`), `frost_crystal` (tăng dmg lên mục tiêu bị chậm `+12%`), `chrono_pendant` (giảm CD kỹ năng `8%` khi bị đánh), `dark_amulet` (giảm sát thương quái đánh mình `-12%`). |

### 7.3 Lộ Trình Nâng Cấp Artifact → Relic & Mở Rộng 12 Bộ Resonance
- **Lộ trình nâng cấp nối tầng (không còn starter chết!)**:
  - **Nhánh Light**: `dawn_ember` → `pilgrims_charm` / `sunbead_rosary` → `reliquary_candle` / `holy_emblem` → `holy_crest` / `golden_gospel` / `sunfire_emblem` → `relic_of_peace` / `relic_of_sol` / `relic_of_aether`.
  - **Nhánh Dark**: `ashen_cinder` → `grave_token` / `sextons_file` → `gravewake_censer` / `shadow_fragment` → `dark_amulet` / `the_isolation` / `shadow_band` / `void_heart` → `relic_of_shadows` / `relic_of_abyss` / `relic_of_blood` / `relic_of_void`.
  - **Nhánh Balance**: `twin_coin` → `equinox_compass` → `concord_seal` / `elemental_core` → `eclipse_fragment` / `duality_codex` / `equinox_crown` / `titan_core` → `relic_of_time` / `relic_of_war` / `relic_of_harmony` / `colossus`.
  - **6 Low-Tier Relics**: `kindled_wick → morning_censer → celestial_charm`, `umbra_mote → dirge_bell → abyssal_talisman`, `level_stone → wayfarers_knot → chrono_pendant`.
- **Mở rộng từ 5 → 12 Resonance Sets** (phủ ~45+ Artifacts & Relics): thêm *Solar Vanguard*, *Stormborn*, *Frostbound*, *Blood Pact*, *Chrono Weaver*, *Sovereign's Echo* (Warden Dragon + Darkness Core + Warden Heart), *Equilibrium Triad*!
- **VFX / SFX / Animation đồng bộ AAA**:
  - Gắn `EffectFeedback` (hạt tinh tế không che màn + âm thanh nhẹ) cho **toàn bộ 9 loại `EquipmentEffectType` đang bị câm** (`BonusDamage`, `DamageScale`, `HealWearer`, `Ignite`, `MobEffectApply`, `MarkState`, v.v.).
  - Nâng cấp **13 sprite đầu game** (`shadow_fragment`, `holy_emblem`, `warden_heart`, `golden_gospel`, `the_isolation`, `duality_codex`, `eclipse_fragment`, `saint_halo`, `darkness_core`, `nether_soul`, `dragon_essence`, `duality_fragment`, `celestial_core`) lên **6–8 frames mượt (`"interpolate": true`)**.
  - Bổ sung đầy đủ `.origin` & `.lore` trong `en_us.json` cho tất cả 39 Artifacts, 6 low-tier relics, `colossus` và sửa 4 món bị mâu thuẫn xuất xứ (`void_crystal`, `darkness_core`, `celestial_core`, `origin_fragment`).

---

## Lộ Trình Triển Khai & Kiểm Chứng (7 Phases — v3.0.0)

> Khi anh chốt duyệt plan này, em sẽ triển khai theo chuẩn **Swarm Multi-Agent (`Verify → Plan → Build → Re-Verify`)** với phân quyền file rạch ròi:

| Phase | Nội dung chính | Giao phẩm & Kiểm thử |
|---|---|---|
| **Phase 1 — Core Bugfix & Reaction Nerf** | Sửa 10 bug Reactions + cân bằng lại toàn bộ 36 Reactions / 6 Hazards / 9 Chains; sửa 4 bug Artifacts/Relics; sửa Mob Rarity Spawn curve & safeguards | Cập nhật `ReactionDamageBalanceTest`, `ControlQuartetTest`, `MobRarityTest`, pass JUnit |
| **Phase 2 — Warden Dragon Boss Framework & New Items** | Đăng ký `WardenDragon` vào `ThreatRegistry`/`BossManager`, 3 Advancements, `sonicPoise` + `WD_HIT_STAGGER`, tạo **8 item mới** (`sovereign_echo_heart`, `sovereign_scale`, `sovereign_resonance_relic`, `warden_dragon_trophy`, `abyssal_ingot`, `astral_prism`, `eclipse_whetstone`, `duality_catalyst`) + texture `32×32` animated `.mcmeta` | `WardenDepthsLootEconomyTest`, `EconomyAndLootBalanceTest`, contact-sheet visual audit |
| **Phase 3 — Eclipse Blade: "Nhật Nguyệt Kiếm Pháp"** | `EclipseMartialState` + `EclipseMartialData` + `EclipseMartialSyncPacket` (Protocol `18`), viết lại `EclipseBladeItem` & `EclipseBladeEvents` (Stage I/II/III stats/passives, combo 4 thức, Hóa Kình, Vận Công 3 tầng + Điểm Hoàn Mỹ, Thân Pháp, Hòa Khí, cơ chế Trấn Phái Sát Long), `EclipseMartialVfxRenderer`, HUD 3 chấm Kiếm Ý, 6 `.ogg` mới | `EclipseMartialStateTest`, cập nhật `EclipseBlade*Test` & `AethernoxBowChargedCadenceTest` |
| **Phase 4 — Rework 11 Faction Weapons, 9 Tridents, Bow & Sabers** | Sửa mọi bug i-frames/CombatState/`isFoil`/multiplayer/friendly-fire; thêm 11 active skills + **4 model 3D GeckoLib mới** (`godslayers_pride`, `voidforged_aegis`, `thunderheart`, `bloodfire_reaver`) + redesign sprite 8-frame 7 kiếm còn lại + `FactionWeaponVfxRenderer` + `TridentImpactVfxRenderer` + Awakened Tridents + 3-stage Aethernox Bow sprites + `.ogg` riêng | Unit tests cho toàn bộ 23 vũ khí, 0 i-frame swallow, contact-sheet & 3D preview audit |
| **Phase 5 — Rework 39 Artifacts & 30 Relics + Recipes & Upgrade Ladders** | Rework các Artifact/Relic yếu/trùng, nối toàn bộ upgrade ladders, mở 12 Resonance Sets, thêm `EffectFeedback` cho 9 effect type câm, nâng 13 sprite lên `interpolate: true`, sửa toàn bộ 15 công thức sai, nối 5 item chết (`dawnblade_sigil`, `dusk_fletching`, `arbiters_fragment`, `transcendent_essence`, `memory_of_the_first`), đồng bộ `en_us.json` & Patchouli v3.0 | `ItemIconIdentityTest`, `RecipeIntegrityTest`, `ArtifactEffectTest`, `AlignmentAudit` 0 drift |
| **Phase 6 — Full Build, JUnit & GameTests** | Bump `mod_version=3.0.0`, chạy toàn bộ JUnit (`~280+` suites) + `runGameTestServer` (`29/29+` passed), kiểm tra `duality-3.0.0.jar` sạch 0 warning | `BUILD SUCCESSFUL`, 0 failures, 0 errors |
| **Phase 7 — Live Visual Re-Verify Swarm & Release** | Mở Minecraft thật: tự tay test & chụp ảnh **Eclipse Blade vs Warden Dragon** (Hóa Kình Sonic Roar + Poise Break `WD_HIT_STAGGER` + Nhật Thực Quy Nguyên), toàn bộ 4 vũ khí 3D mới + 11 active skills, 9 Tridents, Aethernox 3 stages, Reactions mới (Melt 2× vs debuffs gọn), Mob Rarity distribution → tự mở soi từng ảnh → cập nhật docs, commit & push | Toàn bộ ảnh chụp thực tế pass 100%, commit & push lên remote |

---

## Các Điểm Nhỏ Anh Xác Nhận Trước Khi Em Bắt Đầu Code
1. **Phiên bản**: chốt lên **`v3.0.0`** cho đợt đại tu toàn diện này luôn chứ anh?
2. **8 item mới** (`sovereign_echo_heart`, `sovereign_scale`, `sovereign_resonance_relic`, `warden_dragon_trophy`, `abyssal_ingot`, `astral_prism`, `eclipse_whetstone`, `duality_catalyst`) — anh có muốn thêm/bớt món nào không?
3. **4 vũ khí Faction nâng lên 3D GeckoLib** (`godslayers_pride`, `voidforged_aegis`, `thunderheart`, `bloodfire_reaver`) + 7 món còn lại redesign `32×32` 8-frame mượt — hay anh muốn **cả 11 vũ khí Faction đều lên 3D**?
4. **Cơ chế phản ứng trái nghịch (`Nhóm A`)**: anh duyệt 6 phản ứng giữ vai trò sát thương chính (`Melt ×2.0`, `Eclipse ×1.85`, `Steam/Vaporize ×1.65`, `Shatter +4.5`, `Overcharge 3.5+1.25`, `Collapse 4.0`), còn lại 30 phản ứng nerf mạnh dmg & rút ngắn thời lượng về `1.25s–3.0s` đúng ý anh chứ?
