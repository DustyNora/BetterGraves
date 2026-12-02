# BetterGraves

BetterGraves 是一款基于 **Bukkit API** 的 Minecraft 墓地插件，支持 Spigot、Paper 与 Folia 服务端。玩家死亡后，插件可将物品、装备和经验保存在墓地中，并提供多种墓地外观、死亡地点导航、权限控制与持久化存储。

墓地数据与世界标记分别维护。插件启动和运行期间会检查墓地标记；当位置可安全替换时会尝试恢复标记。若原位置已被其他方块占据，插件保留墓地记录和物品，不会覆盖该方块。

## 功能

### 死亡物品与墓地

- 保存玩家主背包、盔甲栏、副手物品以及死亡经验。
- 按物品原槽位恢复；原槽位或装备槽被占用时，将物品放入背包，空间不足时掉落在玩家附近。
- 支持墓地数量上限、有效时间、损坏墓地保留时间、禁用世界、空背包墓地和物品掉落概率设置。
- 支持墓地提示、全息文字、领取权限与破坏进度。
- 支持 YAML 平面文件或 MySQL 存储。存储初始化或记录读取失败时，插件停止加载，避免以空列表覆盖墓地数据。

### 墓地外观

`GraveDisplayType` 提供三种选择：

- `PLAYER_HEAD`：使用墓地主人的玩家头颅方块。
- `DISPLAY_ENTITY`：Paper 1.21.9+ 使用 Mannequin 显示真实玩家模型和皮肤；Bukkit/Spigot 以及较早的 Paper 1.21.x 会自动回退为墓主人头颅展示，墓地数据与交互功能不受影响。
- `CHEST`：使用装饰箱子方块；箱子仅为标记，墓地物品仍保存在 BetterGraves 数据中。

#### 玩家模型及装备展示（Paper 1.21.9+）

Mannequin 从墓地记录重建玩家死亡时的装备外观：

- 盔甲总开关，以及头盔、胸甲、护腿、靴子的独立开关。
- 主手物品和副手物品分别控制；主手使用玩家死亡时选中的快捷栏物品。
- 展示装备是外观副本，不会将墓地物品转移给展示实体，也不会因展示实体死亡而掉落。

#### 展示实体受击

`DisplayEntity.Damage` 的两个选项默认关闭：

- `AllowNonLivingEntities`：允许攻击头颅、文字等非生物展示实体。
- `AllowLivingEntities`：允许攻击 Mannequin 等生物型展示实体。

玩家角色不属于 BetterGraves 展示实体，不受上述开关控制。启用受击后，被破坏的是展示外观；墓地物品不会自动掉落或转移，玩家仍按墓地领取规则操作。

### 回溯指南针

- 重生后可自动获得指向本次死亡墓地的回溯指南针。
- 可选择 `RECOVERY_COMPASS` 或普通指南针，并设置名称、描述、附魔光效和自动发放时间窗口。
- 右键指南针可查看墓地世界、坐标和距离；同一世界且在设定范围内时，会按粒子类型、密度、点位间距和持续时间，向使用者逐段显示动态粒子路径。导航粒子仅发送给指南针使用者。
- 对应墓地领取后，会清理玩家背包中属于该墓地的追踪指南针。

### 发光与可见范围

- 墓地全息文字和头颅/模型发光可分别开关。
- 可自定义发光检测距离、展示实体可见范围、方块亮度、天空亮度及描边颜色。
- `Brightness.Block`、`Brightness.Sky` 为文字/头颅展示实体的渲染亮度（`0–15`），不会提高周围方块亮度；Mannequin 使用实体轮廓发光。
- 墓地文字和头颅/玩家模型发光可分别控制；Mannequin 模式直接为模型添加轮廓发光，并在墓地主人靠近时转向主人，不再叠加悬浮头颅。

### 死亡提示与隐私

创建墓地后，可在聊天中显示玩家名称、头像和墓地坐标。默认 `DeathNotice.Visibility: PRIVATE`，只有墓地主人能看到坐标；设为 `PUBLIC` 后广播给在线玩家。名称与头像可分别隐藏。Paper 服务端可渲染聊天头像对象；查看头像需要使用 Minecraft 1.21.9 或更新版本的客户端。Bukkit/Spigot 服务端会兼容显示带颜色的文字提示。此设置只控制 BetterGraves 墓地提示，不会改变 Minecraft 原生死亡消息。

### 服务端与插件适配

- Folia-aware 区域调度，玩家、展示实体和世界方块操作在所属区域执行。
- NBTAPI、Slimefun 和 PvPManager 为可选依赖；NBTAPI 用于物品 NBT 规则。

## 安装

1. 使用兼容 Bukkit API 的 Spigot、Paper 或 Folia 服务端，并确认符合下方运行要求。
2. 下载 BetterGraves 插件 JAR，放入服务器 `plugins/` 目录。
3. 启动服务器，按需编辑自动生成的 `plugins/BetterGraves/Config.yml` 和 `plugins/BetterGraves/nbt_rules.yml`。
4. 在游戏内执行 `/graves help` 查看命令。

## 命令

所有命令使用 `/graves` 根命令。帮助内容会根据执行者权限显示。

| 命令 | 说明 |
|---|---|
| `/graves help` | 查看可用命令 |
| `/graves graves` | 查看自己的墓地 |
| `/graves graves <玩家名>` | 查看指定玩家的墓地 |
| `/graves claimgrave` | 领取附近自己的墓地 |
| `/graves compass` | 获取指向最近墓地的回溯指南针 |
| `/graves teleport` | 传送到自己的最近墓地 |
| `/graves viewgrave` | 查看准星所指墓地的物品 |
| `/graves allgraves [玩家名]` | 通过菜单查看墓地 |
| `/graves allbrokengraves [玩家名]` | 查看仍可恢复的损坏墓地 |
| `/graves checkvalidgraves` | 检查并处理无效墓地 |
| `/graves killgravesradius` | 移除自身附近的 BetterGraves 标记 |
| `/graves reload` | 重载插件配置 |
| `/graves perms` | 查看命令权限 |
| `/graves gengrave <玩家名>` | 在当前位置生成测试墓地 |

### 权限

| 权限 | 默认值 | 说明 |
|---|---|---|
| `BetterGraves.AllowGrave` | 所有人 | 允许创建墓地 |
| `BetterGraves.BreakOtherGraves` | OP | 允许破坏他人墓地 |
| `BetterGraves.Reload` | OP | 重载插件 |
| 其他 `BetterGraves.*` | OP | 管理、查询和测试命令 |

## 配置

主要配置文件：

- `plugins/BetterGraves/Config.yml`：存储、墓地外观、规则、导航和提示设置。
- `plugins/BetterGraves/nbt_rules.yml`：物品 NBT 匹配规则。
- `plugins/BetterGraves/Graves.yml`：YAML 存储模式下的墓地数据，通常无需手动编辑。

### 玩家模型及装备

```yaml
GraveDisplayType: DISPLAY_ENTITY

DisplayEntity:
  ShowPlayerModel: true
  ShowArmor:
    Enabled: true
    Helmet: true
    Chestplate: true
    Leggings: true
    Boots: true
  ShowMainHand: true
  ShowOffHand: true
  Damage:
    AllowNonLivingEntities: false
    AllowLivingEntities: false
```

`ShowArmor.Enabled` 是盔甲总开关；启用后仍可逐项控制每个盔甲槽。`ShowMainHand` 和 `ShowOffHand` 分别控制手持物展示。两类展示实体受击选项默认关闭。

### 文字和头颅发光

```yaml
GlowingEffect:
  Enabled: true
  Distance: 64
  Text: true
  Head: true
  ViewRange: 96
  Brightness:
    Block: 15
    Sky: 15
  Color: AQUA
```

- `Enabled`：发光效果总开关。
- `Distance`：墓地主人触发发光效果的距离。
- `Text`、`Head`：分别控制文字和头颅/模型发光。
- `ViewRange`：文字及头颅展示实体的客户端可见范围。
- `Brightness.Block`、`Brightness.Sky`：展示亮度，范围 `0–15`。
- `Color`：描边颜色，支持 Bukkit 颜色名称或 `#RRGGBB`。

### 回溯指南针

```yaml
RecoveryCompass:
  Enabled: true
  UseRecoveryCompass: true
  EnchantedGlow: true
  RespawnWindow: 5m
  ParticleGuide:
    Enabled: true
    MaxDistance: 256 # 0 表示不限距离
    Particle: ENCHANT
    Count: 3
    StepSize: 3
    StepTicks: 1
    DurationTicks: 100
    Cooldown: 2s
```

`Particle` 使用 Bukkit 粒子名称；`Count` 控制每个路径点的粒子数量，`StepSize` 控制路径点间距，`StepTicks` 控制点位播放间隔，`DurationTicks` 限制整条动画时长。路径只发给使用指南针的玩家；`MaxDistance: 0` 表示不限制距离。时间支持 `30s`、`5m`、`2h`、`7d` 等格式。关闭自动发放后，仍可通过 `/graves compass` 手动获取指南针。

### 死亡提示隐私

```yaml
DeathNotice:
  Enabled: true
  Visibility: PRIVATE
  ShowPlayerName: true
  ShowPlayerHead: true
  Format: '<green>%player% 的墓地位置：<white>%x%, %y%, %z% <gray>(%world%)'
```

`Visibility` 可设为 `PRIVATE` 或 `PUBLIC`；默认只向墓地主人显示。提示格式支持 `%player%`、`%world%`、`%x%`、`%y%`、`%z%` 占位符。Paper 服务端按 MiniMessage 解析格式；Bukkit/Spigot 使用常见颜色标签的兼容文本格式。聊天头像需要 Minecraft 1.21.9 或更新版本的客户端。

### 存储

默认 `DataStorage: FLATFILE`。设置为 `MYSQL` 可启用 MySQL；数据库连接参数在 `Database` 配置段中设置。YAML 墓地数据保存在插件目录中，通常不需要手动编辑。

## 运行要求

- Minecraft Java Edition：1.21 或更新版本；服务端须兼容 Bukkit API，可使用 Spigot、Paper 或 Folia。
- Java：JDK 21 或更新版本。
- 完整 Paper Mannequin 玩家模型需要 Paper 1.21.9 或更新版本；Spigot/Bukkit 和较早 Paper 版本会自动使用玩家头颅展示作为兼容回退，其余墓地功能支持 Minecraft 1.21+。
- 完整 Mannequin 玩家模型由 Paper API 提供；Bukkit API 提供墓地基础功能和文字展示。聊天头像只在 Paper 服务端开启，且要求 Minecraft 1.21.9+ 客户端。
- NBTAPI、Slimefun 和 PvPManager 是可选软依赖。