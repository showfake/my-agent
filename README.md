# My Agent

基于 JavaFX + AgentScope Java 的桌面聊天客户端，支持 OpenAI 兼容模型、自定义 `baseUrl` / `apiKey` / `modelName`、中英文界面切换，以及浅色 / 深色 / 跟随系统主题。

English: A JavaFX desktop chat client powered by AgentScope Java, with OpenAI-compatible model settings, Chinese/English UI switching, and light/dark/system themes.

## 环境要求

- JDK 25
- Maven 3.9+

建议明确使用 JDK 25 构建：

```bash
JAVA_HOME=/path/to/jdk-25 mvn clean package
```

当前本机示例：

```bash
JAVA_HOME=/Users/admin/Library/Java/JavaVirtualMachines/corretto-25.0.4/Contents/Home mvn clean package
```

## 开发运行

开发阶段推荐直接用 JavaFX Maven 插件运行：

```bash
mvn javafx:run
```

如果本机默认 Java 不是 25，使用：

```bash
JAVA_HOME=/path/to/jdk-25 mvn javafx:run
```

## 打包

执行：

```bash
mvn clean package
```

构建产物：

- `target/my-agent-1.0-SNAPSHOT.jar`：薄 JAR，只有应用代码、资源、`Main-Class` 和 manifest classpath。
- `target/lib/`：运行依赖目录，包含 JavaFX、AgentScope Java 及其传递依赖。
- `target/my-agent-1.0-SNAPSHOT-dist.zip`：可分发压缩包，包含应用 JAR、`lib/` 和启动脚本。

项目默认不使用 fat jar。JavaFX 桌面应用更适合用“小应用 JAR + lib 目录”的方式分发，依赖清晰，更新和排查问题也更方便。

English: The default package is a thin executable jar plus a `lib/` directory, not a fat jar.

## 体积说明

当前应用只支持 OpenAI 兼容模型。AgentScope Java 2.0.1 已将模型实现拆分为独立扩展，因此项目显式依赖 `agentscope-core` 和 `agentscope-extensions-model-openai`，不会再通过 core 间接引入 Gemini、Anthropic 等其它模型提供方。

`pom.xml` 仍对 core 做保守的运行时瘦身：排除当前桌面功能没有使用的 MCP 和 Tree-sitter，并由应用直接管理 ChatStore 使用的 SQLite JDBC 版本。

当前实测结果：

- `target/my-agent-1.0-SNAPSHOT.jar`：约 22 KB。
- `target/lib/`：约 20 MB，35 个运行依赖。
- `target/my-agent-1.0-SNAPSHOT-dist.zip`：约 18 MB。

瘦身前的对比：

- `target/lib/`：约 60 MB，80 个运行依赖。
- `target/my-agent-1.0-SNAPSHOT-dist.zip`：约 55 MB。

如果后续启用其它模型，需要添加对应的 `agentscope-extensions-model-*` 依赖；启用 MCP 或代码解析能力时，再按实际功能移除 core 下对应的 exclusion。

## 打包后运行

在项目目录内，打包后推荐通过分发脚本运行。脚本会把 JavaFX 平台 JAR 放到 module path，避免 JavaFX 从 unnamed module 加载时打印 unsupported configuration warning：

```bash
mvn clean package
unzip target/my-agent-1.0-SNAPSHOT-dist.zip
cd my-agent-1.0-SNAPSHOT
bin/my-agent
```

Windows:

```cmd
bin\my-agent.cmd
```

注意：应用 JAR 依赖同级的 `lib/` 目录。不要只单独复制 `target/my-agent-1.0-SNAPSHOT.jar`。

应用设置会保存到运行 JAR 所在目录的 `my-agent.properties`。后续本地存储统一放在同目录的 `storage/` 下，移除应用时删除解压目录即可清理配置和数据。

日志会同时输出到控制台和运行 JAR 所在目录的 `resource/logs/`。文件名为 `my-agent-0.log`、`my-agent-1.log` 等，单个文件约 5 MB 后滚动，最多保留 5 个文件。

## 分发建议

内部测试或开发交付：

- 直接分发 `target/my-agent-1.0-SNAPSHOT-dist.zip`。
- 对方解压后运行 `bin/my-agent` 或 `bin\my-agent.cmd`。
- 对方机器需要安装 JDK/JRE 25。

面向普通用户正式分发：

- 推荐后续使用 `jpackage` 生成 macOS `.app` / `.dmg`。
- `jpackage` 可以捆绑兼容 JavaFX 26 的 runtime，用户不需要自己安装 JDK。
- 当前 `dist.zip` 的结构已经接近 `jpackage --input` 所需形态：应用 JAR + `lib/` 目录。

### macOS DMG 打包

当前 macOS 桌面分发推荐使用 JDK 25 自带的 `jpackage`。DMG 只能在 macOS 上构建；Apple Silicon 和 Intel 机器会分别生成对应架构的运行时镜像，如需同时分发两种架构，需要分别在对应架构环境打包。

准备环境：

- macOS
- JDK 25；脚本使用 Java source-file 方式直接运行，不需要先执行 `javac`
- Maven 3.9+


```bash
JDK_HOME=/Users/admin/Library/Java/JavaVirtualMachines/corretto-25.0.4/Contents/Home java -Djava.awt.headless=true scripts/PackageMacosDmg.java
```

默认会启用 jlink 裁剪。如需保留 JDK 的全部模块、原生命令、调试信息、man pages 和头文件，可在同一条命令中关闭：

```bash
JLINK_TRIM=false JDK_HOME=/Users/niyin/Library/Java/JavaVirtualMachines/corretto-26.0.2.1/Contents/Home java -Djava.awt.headless=true scripts/PackageMacosDmg.java
```

Windows 默认同样启用裁剪：

```bat
C:\Users\12439\.jdks\jbr-25.0.4\bin\java scripts\PackageWindowsExe.java
```

Windows CMD 中关闭裁剪：

```bat
set JLINK_TRIM=false && C:\Users\12439\.jdks\jbr-25.0.4\bin\java scripts\PackageWindowsExe.java
```

脚本会自动生成一个基础 `.icns`。如果已经有正式应用图标，可以额外传入 macOS `.icns` 覆盖：

```bash
APP_ICON=/path/to/MyAgent.icns java -Djava.awt.headless=true scripts/PackageMacosDmg.java
```

输出文件：

- `target/jpackage/My Agent-1.0.0.dmg`

脚本会自动完成：

- 执行 `mvn clean package`。
- 准备干净的 `target/jpackage-input/`，只放应用 JAR、`lib/` 和空 `plugins/` 目录。
- 生成 `.icns` 图标和 DMG 背景资源；如果设置了 `APP_ICON`，则使用传入的正式图标。
- 默认通过 jlink 只保留桌面 UI、网络、SQLite、TLS、JFR 和本地化所需的 Java 模块，并压缩运行时镜像；`JLINK_TRIM=false` 时改为保留 JDK 全部模块且不剥离运行时内容。
- 只在原生安装包的私有输入副本中保留当前操作系统和 CPU 架构对应的 sqlite-jdbc 原生库；通用 Maven/ZIP 产物仍保留完整跨平台依赖。
- 使用 `jpackage --type app-image` 生成 `target/jpackage/My Agent.app`。
- 将 jpackage 原生启动器保留为 `Contents/MacOS/My Agent.bin`，再用 `src/main/dist/macos/my-agent-launcher` 包一层。
- 使用 `jpackage --type dmg --app-image` 生成带背景、Applications 别名和拖拽布局的 `target/jpackage/My Agent-1.0.0.dmg`。

macOS 启动器会在 JVM 启动前读取：

```text
~/Library/Application Support/My Agent/my-agent.properties
```

并把 `jvmMemoryProfile` 转换为启动参数：

- `SMALL`：小档，堆上限 256M，并限制主要非堆区域。
- `MEDIUM`：中档，堆上限 512M，并限制主要非堆区域。
- `LARGE`：大档，堆上限 1G，并限制主要非堆区域。
- `UNLIMITED`：不追加堆和非堆上限。

具体 JVM 参数统一维护在 `src/main/dist/config/jvm-options.properties`；命令行启动脚本会在运行时读取它，macOS / Windows 打包脚本会读取同一个文件并把通用 JVM 参数写入 jpackage `.cfg`。

所有档位都会启用 G1、字符串去重、Compact Strings，降低空闲堆保留比例，并让 G1 约每 5 分钟做一次周期性并发回收。JavaFX Prism 的原生 GPU 纹理池也限制为 128M、以 32M 为回收目标，避免 Retina 窗口在 Java 堆很小时仍保留数百 MB 图形资源。这里的内存档位限制的是 JVM 堆和主要非堆区域；操作系统看到的进程内存还会包含 JavaFX/native 图形资源、线程、动态库映射等，所以不会严格等于 `-Xmx`。

应用在 DMG / `.app` 形态下也会通过 `-Dmyagent.app.dir` 使用同一个 Application Support 目录保存设置、日志和本地存储。

安装验证：

1. 双击打开 `target/jpackage/My Agent-1.0.0.dmg`。
2. 将 `My Agent.app` 拖到 `Applications`。
3. 从 `Applications` 启动应用。
4. 进入设置页，保存一次配置，确认应用可以正常读写本地设置。

注意事项：

- `jpackage` 会把 Java 运行时打进 `.app`，用户机器不需要额外安装 JDK/JRE。
- `Contents/runtime/.../lib/server` 是 HotSpot Server VM，也就是实际执行应用的 JVM，不是项目的服务端组件，不能删除。裁剪针对的是 `jdk.httpserver`、编译器、JShell、javadoc、jpackage 等未使用模块。
- 默认运行时模块集合适用于当前内置功能。若第三方插件直接依赖少量其他 JDK 模块，可在裁剪开启时通过 `RUNTIME_MODULES` 传入完整模块列表进行扩展；若需要完整 JDK 兼容性，可设置 `JLINK_TRIM=false`，此时 `RUNTIME_MODULES` 不生效且安装包会明显变大。
- 当前 `target/jpackage-input` 只放应用 JAR、`lib/` 和空 `plugins/` 目录；应用 JAR 的 manifest 会继续从 `lib/` 加载依赖。
- DMG 的 Finder 布局由 `jpackage` 的 macOS 打包器写入；如果打开旧 DMG 仍看到空白布局，请先推出旧挂载卷再重新打开新生成的 `.dmg`。
- 如需正式对外分发，还需要在替换启动器之后补充 Apple Developer ID 签名和 notarization；未签名 DMG 在其他机器上可能触发 Gatekeeper 提示。

## 多语言说明

应用当前内置两种界面语言：

- `zh-CN`：中文
- `en-US`：English

使用方式：

1. 打开应用。
2. 进入 `设置栏` / `Settings`。
3. 在 `语言` / `Language` 下拉框中选择语言。
4. 点击 `保存设置` / `Save settings`。
5. 界面文案会立即刷新，并在下次启动时保留选择。

语言资源文件：

- `src/main/resources/com/myagent/myagent/messages_zh_CN.properties`
- `src/main/resources/com/myagent/myagent/messages_en_US.properties`

如需新增语言，例如日语：

1. 新增资源文件：`messages_ja_JP.properties`。
2. 在 `AppLanguage` 中添加对应枚举值。
3. 补齐所有文案 key。
4. 重新执行 `mvn clean package`。

English: The UI language can be changed in Settings. Translation files live under `src/main/resources/com/myagent/myagent/`.

## 项目结构

- `AGENTS.md`：Codex / agent 项目级约束，包含后续 UI 修改必须遵循的 IntelliJ IDEA 风格设计系统。
- `com.myagent.myagent.app`：JavaFX 应用启动。
- `com.myagent.myagent.ui`：聊天栏、设置栏、主题切换、界面状态。
- `com.myagent.myagent.llm`：AgentScope Java / OpenAI 兼容模型调用和插件化 agent runtime。
- `com.myagent.myagent.plugin`：插件 manifest、加载器、注册表和宿主插件 API。
- `com.myagent.myagent.config`：本地设置、主题模型、明文配置存储。
- `com.myagent.myagent.i18n`：语言枚举和资源包读取。

## 插件目录

应用启动时会扫描运行目录下的 `plugins/`，支持 skill-only、Java JAR、MCP 预留三类插件形态。当前 v1 只在启动时加载插件，修改后需要重启应用。

目录示例：

```text
plugins/
  community/
    weather/
      plugin.json
      plugin.jar
      lib/
      skills/
```

每个插件目录必须包含 `plugin.json`。Java 插件实现 `com.myagent.myagent.plugin.MyAgentPlugin`，通过 `PluginContext` 注册 AgentScope `@Tool`、`AgentTool`、`AgentSkillRepository` 或模型 provider。Skill-only 插件只需要 manifest 和 `skills/*.md`。

插件包文件保持只读；插件运行数据写入 `storage/plugins/{pluginId}/`，工作目录为 `storage/plugins/{pluginId}/work`。详细模板见 `plugins/README.md`，示例插件见 `docs/plugins/community/hello-tool/`。

## 常见问题

### 为什么 `java -jar target/my-agent-1.0-SNAPSHOT.jar` 仍然需要 `target/lib/`？

因为这是薄 JAR 打包方式。JAR 的 `MANIFEST.MF` 中写了 `Class-Path: lib/...`，运行时会从旁边的 `lib/` 加载依赖。

### 为什么 dist zip 仍然有几十 MB？

主要体积来自 JavaFX 原生库、AgentScope Java 及其传递依赖。薄 JAR 可以让应用本体很小，但完整分发包必须带上运行依赖。

### 看到 JavaFX native access warning 怎么办？

启动脚本已通过 `--enable-native-access=javafx.graphics` 为 JavaFX 图形模块开放所需的原生访问。开发运行和正式分发都应使用 JDK/JRE 25；正式分发建议用 `jpackage` 捆绑 runtime，以减少用户环境差异。
