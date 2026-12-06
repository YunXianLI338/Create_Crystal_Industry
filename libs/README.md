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
