# 谷歌 Android 现代官方范式（Modern Android Development）

> **核心结论**：现代 Android 开发的官方形态 = **1 个 Activity（`:app` 的 `MainActivity`，继承 `ComponentActivity`）+ 纯 Jetpack Compose + Navigation Compose / Nav3 + 多模块（feature / core / data 垂直切分）**。官方定位是「在现代 Android 开发中，应用由 1 个 activity 组成」；`activity` 类型目的地仅留给第三方 SDK 或迁移过渡期。参考实现：**Now in Android**。

---

## 一、架构分层全景

```
:app（application / entry）
  ├── MainActivity            ← 唯一 Activity 入口
  ├── AppNavHost              ← 根导航，组合各 feature 子图
  ├── AppTheme                ← 主题/设计系统装配
  └── @HiltAndroidApp App
          │ 依赖 feature，提供根导航
          ▼
:feature:*  （业务，按领域垂直切分）
  home / search / detail / settings
          │ 依赖 core / data，不依赖其他 feature
          ▼
:core:*     （横切基础能力）      :data:* / :domain（数据层，SSOT）
  ui / designsystem              repository / local(Room)
  navigation / common / model    remote(Retrofit) / domain(UseCase)
```

**核心约束**：`app → feature → core/data` 单向依赖。feature 之间**禁止互赖**；跨 feature 跳转只走 `:core:navigation` 里的 Route 契约，不直接引用对方 Composable。

---

## 二、官方推荐模块类型

| 模块 | 职责 | 可依赖 |
|---|---|---|
| `:app` | 入口、Application、根 NavHost、DI 装配、主题组合 | feature / core / data |
| `:feature:x` | 一个业务领域：Screen + ViewModel + 子图（`XNavGraph`） | core / data，**不依赖其他 feature** |
| `:core:ui` / `designsystem` | 通用 Composable、主题、组件库 | core:common, core:model |
| `:core:navigation` | 路由常量 / `@Serializable` Route 契约、NavController 扩展 | 无业务依赖 |
| `:core:model` | 跨层共享领域模型（纯 Kotlin） | 无 |
| `:core:data` / `:data:*` | Repository、DataSource、缓存策略（SSOT） | core:model, core:network |
| `:core:testing` | 测试规则、fake、Hilt 测试替换 | 测试相关 |

**粒度判断**：小项目把 data 放单模块没问题；当模块内出现两个领域（如 book 与 payment 混放）或改动会跨目录级联时才拆。过度拆分同样是反模式。

---

## 三、MainActivity 单入口实现

**原则**：只做宿主，不做业务。

- 继承 `ComponentActivity`，**不继承** `AppCompatActivity`（纯 Compose 无 Fragment）
- `onCreate` 只调 `setContent { App() }`，不写页面逻辑
- Intent / Deep Link 在 `onNewIntent` 转成事件流，下沉给 Compose 层
- `@AndroidEntryPoint` 交给 Hilt，ViewModel 走 `hiltViewModel()`

```kotlin
// :app/.../MainActivity.kt
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                AppNavHost(startDestination = HomeRoute)
            }
        }
    }
}
```

### 冷启动 / Deep Link 处理顺序

1. **冷启动 onCreate**：系统拉起唯一 Activity，Compose 树挂载；`AppNavHost` 用 `rememberNavController()` 建控制器，`startDestination` 决定首屏。
2. **解析 Intent**：从 `intent.data` / `extras` 提取 deep link，解析成 Route 对象，通过 `LaunchedEffect` 或 `Channel` 发给 NavHost 层，**不在 Activity 直接 navigate**。
3. **NavHost 响应**：`navController.navigate(route)`；详情页需「虚拟返回栈」时 `popBackStack(HomeRoute, inclusive = false)` 再 push Detail，避免返回键直接退出 App。
4. **ViewModel 取数**：Route 用 `@Serializable`，ViewModel 通过 `SavedStateHandle.toRoute<DetailRoute>()` 拿 id，从 Repository（SSOT）取数据，UI 只观察 `StateFlow`。

---

## 四、多模块导航（Navigation Compose）

**解耦关键**：feature 不暴露 Composable，只暴露 `NavGraphBuilder` 扩展。

```kotlin
// :core:navigation — 路由契约，无业务依赖
@Serializable data class DetailRoute(val id: String)

// :feature:detail — 对外只给这一个入口
fun NavGraphBuilder.detailGraph(navController: NavController) {
    composable<DetailRoute> { entry ->
        val args = entry.toRoute<DetailRoute>()
        DetailScreen(id = args.id, onBack = { navController.popBackStack() })
    }
}

// :app — 根图只做组合，不认识 DetailScreen
@Composable
fun AppNavHost(startDestination: Any) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = startDestination) {
        homeGraph(nav)
        detailGraph(nav)     // feature 自注册
        settingsGraph(nav)
    }
}
```

**Nav3（2025 新库）差异**：返回栈是 `mutableStateListOf<Route>`，用 `NavDisplay` 渲染，跳转 = 增删栈元素，更适合多模块与大屏多窗格；老项目继续用 Navigation Compose（Nav2）也完全合规。

---

## 五、依赖规则：必须遵守 / 必须避免

| 项 | 推荐 / 禁止 |
|---|---|
| Activity 数量 | ✅ 1 个 MainActivity（纯 Compose）；第三方 SDK 或迁移期例外 |
| Fragment | ❌ 不混用（纯 Compose 不需要，旧 XML 页面才保留） |
| feature 互赖 | ❌ 禁止，用 `:core:navigation` 的 Route 契约代替 |
| 状态流向 | ✅ UDF：事件上行、状态下行，SSOT 在数据层 |
| 跨层访问 | ❌ UI 直接碰 DataSource / Retrofit |
| DI | ✅ Hilt，每模块 `@Module` 装到 `SingletonComponent` |
| 模块划分依据 | 按**领域**切分业务，不按「层」硬切多个 data 模块 |
| 性能 | ✅ R8 + Baseline Profile + Macrobenchmark |

---

## 六、最小目录骨架

```
root/
├─ app/                  # :app — MainActivity + AppNavHost
├─ feature/
│  ├─ home/              # :feature:home
│  ├─ detail/
│  └─ settings/
├─ core/
│  ├─ ui/  ├─ designsystem/  ├─ navigation/  ├─ model/
├─ data/
│  ├─ repository/  ├─ local/  └─ remote/
├─ domain/               # 可选：UseCase
└─ build-logic/          # 约定插件，统一 compileSdk / Compose 版本
```

---

**依据**：Android Developers《应用架构指南》《应用模块化指南》《设计导航图》《activity 简介》及 Nav3 发布说明；参考实现 **Now in Android**。
