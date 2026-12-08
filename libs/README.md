# libs

## sable-companion-common-1.21.1-1.6.0.jar

Sable（机械动力：航空学的物理结构底座）的 **companion API**，只用于编译期（`compileOnly`），
**不会**被打进本模组的 jar，也不会出现在运行期 classpath 上——运行时由玩家自己安装的 Sable
通过 `META-INF/jarjar` 提供同一份类。

### 为什么放一份进仓库

本机连不上任何 Maven 仓库（`maven.neoforged.net` / `repo1.maven.org` 全部握手失败，只有 GitHub 可用），
把 jar 放进仓库才能保证 anywhere 都能离线构建。上游的原始构件没有单独的 Maven 坐标，它只以 jar-in-jar
的形式躺在大 jar 里：

- 来源：`sable-neoforge-1.21.1-2.0.6.jar` → `META-INF/jarjar/sable-companion-common-1.21.1-1.6.0.jar`
- 大小：35,444 字节（只含接口与数学类，不含任何 Minecraft 之外的实现）
- 升级 Sable 时同步替换这个文件，并核对 `dev.ryanhcode.sable.companion.SableCompanion` /
  `SubLevelAccess` / `Pose3dc` 的签名是否还和 `integration/sable/SableBridge.java` 里用的一致。

### 许可

MIT，见 jar 内 `LICENSE`（随本目录一起分发）：

```
MIT License

Copyright (c) 2026 RyanHCode
```

### 为什么不是整个 sable jar

`sable-neoforge-*.jar` 有 13 MB，且要用的类全在它的 jar-in-jar 里——Gradle 的 `compileOnly files(...)`
看不到 jar 内的嵌套 jar，只能解出来单独引用。

## mixinlite（不在本目录，走 Maven 坐标）

[MixinLite](https://github.com/MoePus/MixinLite) 0.2.0：给 Mixin 追加两种注入器——
`@InjectLite`（注入回调但不分配 `CallbackInfo`）和 `@MethodScope`（enter/exit 成对包住方法体，
不装箱）。我们用它在高频注入点上省掉每次调用的 `CallbackInfo` / `CallbackInfoReturnable` 分配。

坐标 `org.mixinlite:mixinlite:0.2.0`，仓库 `https://moepus.github.io/MixinLite/`，
在 `build.gradle` 的 `repositories` 里用 `exclusiveContent` 把这个 group 独占给它。

### 为什么用坐标而不是放一份 jar 在这里

这份要有 **jarJar 身份**，而身份必须和别的模组内嵌的同一份库对得上，否则会崩游戏：

- 本地文件依赖（`files(...)`）没有 maven 坐标，moddev 会记成 `group=""` + 版本 = 文件 MD5，
  产物 `META-INF/jarjar/metadata.json` 里是 `"" : "MixinLite" [c79f0ae6...]`；
- 别的模组若按 `org.mixinlite:mixinlite` 内嵌同一份库，FML 的 `JarSelector` 只按
  `(group, artifact)` 合并版本，两个 identifier 互不相干，于是两份副本都被加载；
- `UniqueModListBuilder` 再按 jar 模块名分组库文件，同名超过一份就报
  `fml.modloadingissue.duplicate_mod`（日志 `Found duplicate plugins or libraries:`）并
  **抛异常终止启动**——这份 jar 的 `Automatic-Module-Name` 是 `MixinLite`，两份必然同名。

换成本地 maven 布局（`repo/org/mixinlite/...` + 手写 pom）也能解决身份问题，但坐标仓库本身
可用，就直接用官方仓库，少维护一个目录。

### 和 sable companion 的区别：这份要**打进**本模组

`compileOnly` + `runtimeOnly` + `jarJar`：编译期用类路径，打包时由 `jarJar` 塞进
`META-INF/jarjar/`，玩家不需要额外装 MixinLite。

`runtimeOnly` 是给**开发环境**用的，不是冗余：`jarJar` 只在打包产物里生效，`runClient`
不会把嵌套 jar 挂上运行期 classpath。少这一行的话，Mixin 会用 `Class.forName` 去加载
`org.mixinlite.platform.MixinLiteConfigPlugin` 并失败，日志里是一行
`Error loading companion plugin class [...] ClassNotFoundException`；随后插件 `onLoad`
没跑、两个注入器没注册，所有 `@InjectLite` 会被 Mixin **静默跳过**（注入了个寂寞，
既不报错也不生效）——2026-12-06 实际踩过：成就和共振过滤器描边同时失效，查日志才定位到。

### 来源与校验

- 坐标：`org.mixinlite:mixinlite:0.2.0`，仓库 `https://moepus.github.io/MixinLite/`
- 版本号在 `gradle.properties` 的 `mixinlite_version`；升级时改那一处即可
- 大小：36,374 字节；SHA256 `83ABBE95311D9EC77CE4E91CD2A31FD8E50F835CC7B7E484D2F98703DB3B44B2`
  （解包 `META-INF/jarjar/mixinlite-0.2.0.jar` 核对，应与此一致）
- jar 内 `META-INF/MANIFEST.MF` 写着 `MixinConfigs: mixinlite.init.mixins.json` + `FMLModType: GAMELIBRARY`。
  **但 FML 4.0.43（NeoForge 21.1.248）不读 manifest 里这个属性**（配置只来自 mods.toml 的 `[[mixins]]`
  或 `--mixinConfig` 启动参数，见 `ModFile.identifyMods()` / `LoadingModList.addMixinConfigs()`），
  所以本模组把上游那份 4 行配置复制成 `src/main/resources/mixinlite.init.mixins.json`，
  在 `neoforge.mods.toml` 里用 `[[mixins]]` 注册——插件 `org.mixinlite.platform.MixinLiteConfigPlugin`
  在 `onLoad` 里把两个注入器注册进 Mixin。
- 升级时核对：`InjectLite` 的属性表（method/at/cancel/cancelOnNonNull/remap）与
  `MixinLiteBootstrap.init()` 是否仍只注册这两个注入器。

### 许可

MIT，Copyright (c) 2026 MoePus。MIT 要求在分发副本里带上版权声明与许可全文，所以
jar 由 `jarJar` 原样打进 `META-INF/jarjar/`（一个字节没改，SHA256 与上游一致），
其内部的 `META-INF/LICENSE` 就是那份声明与全文，本仓库不再另抄一份。

jar 内还有 `META-INF/LICENSE_MixinExtras`（MIT，Copyright (c) 2022-present LlamaLad7），
是上游自带的第三方声明，同样随 jar 一起分发。

我们从这个 jar 里复制的唯一内容，是那 4 行 `mixinlite.init.mixins.json`（注册插件用）；它的
许可同样由随模组分发的 jar 与其 `META-INF/LICENSE` 覆盖。
