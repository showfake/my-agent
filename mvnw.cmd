@REM ----------------------------------------------------------------------------
@REM 由 Apache 软件基金会（ASF）根据一个或多个贡献者
@REM 许可协议授权。详情请参阅随本文件分发的 NOTICE 文件，
@REM 以获取关于版权所有权的更多信息。ASF 依据 Apache 许可证
@REM 2.0 版（以下简称“许可证”）向您授权本文件；
@REM 除非遵守许可证，否则不得使用本文件。您可以从以下地址
@REM 获取许可证副本：
@REM
@REM    https://www.apache.org/licenses/LICENSE-2.0
@REM
@REM 除非适用法律要求或书面同意，否则依据许可证分发的软件
@REM 均按“原样”提供，不附带任何明示或暗示的担保或条件。
@REM 详见许可证中有关特定语言许可权限与限制
@REM 的条款。
@REM ----------------------------------------------------------------------------

@REM ----------------------------------------------------------------------------
@REM Maven 启动批处理脚本
@REM
@REM 必需的环境变量：
@REM JAVA_HOME - JDK 主目录所在位置
@REM
@REM 可选的环境变量
@REM M2_HOME - maven2 安装主目录所在位置
@REM MAVEN_BATCH_ECHO - 设为 'on' 可开启批处理命令的回显
@REM MAVEN_BATCH_PAUSE - 设为 'on' 可在结束前等待按键
@REM MAVEN_OPTS - 运行 Maven 时传递给 Java 虚拟机的参数
@REM     e.g. to debug Maven itself, use
@REM set MAVEN_OPTS=-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=y,address=8000
@REM MAVEN_SKIP_RC - 用于禁用加载 mavenrc 文件的标志
@REM ----------------------------------------------------------------------------

@REM 为防止 MAVEN_BATCH_ECHO 设为 'on' 时回显，所有 REM 行均以 '@' 开头
@echo off
@REM 设置命令窗口的标题
title %0
@REM 将 MAVEN_BATCH_ECHO 设为 'on' 可开启回显
@if "%MAVEN_BATCH_ECHO%" == "on"  echo %MAVEN_BATCH_ECHO%

@REM 将 %HOME% 设置为等同于 $HOME 的值
if "%HOME%" == "" (set "HOME=%HOMEDRIVE%%HOMEPATH%")

@REM 在本脚本之前执行用户自定义脚本
if not "%MAVEN_SKIP_RC%" == "" goto skipRcPre
@REM 检查前置脚本，分别尝试旧的 .bat 后缀和 .cmd 后缀各一次
if exist "%USERPROFILE%\mavenrc_pre.bat" call "%USERPROFILE%\mavenrc_pre.bat" %*
if exist "%USERPROFILE%\mavenrc_pre.cmd" call "%USERPROFILE%\mavenrc_pre.cmd" %*
:skipRcPre

@setlocal

set ERROR_CODE=0

@REM 为了将内部变量与可能运行的后置脚本隔离开，我们再使用一层 setlocal
@setlocal

@REM ==== 开始校验 ====
if not "%JAVA_HOME%" == "" goto OkJHome

echo.
echo Error: JAVA_HOME not found in your environment. >&2
echo Please set the JAVA_HOME variable in your environment to match the >&2
echo location of your Java installation. >&2
echo.
goto error

:OkJHome
if exist "%JAVA_HOME%\bin\java.exe" goto init

echo.
echo Error: JAVA_HOME is set to an invalid directory. >&2
echo JAVA_HOME = "%JAVA_HOME%" >&2
echo Please set the JAVA_HOME variable in your environment to match the >&2
echo location of your Java installation. >&2
echo.
goto error

@REM ==== 结束校验 ====

:init

@REM 查找项目根目录，即包含 ".mvn" 文件夹的目录。
@REM 若未找到，则回退到当前工作目录。

set MAVEN_PROJECTBASEDIR=%MAVEN_BASEDIR%
IF NOT "%MAVEN_PROJECTBASEDIR%"=="" goto endDetectBaseDir

set EXEC_DIR=%CD%
set WDIR=%EXEC_DIR%
:findBaseDir
IF EXIST "%WDIR%"\.mvn goto baseDirFound
cd ..
IF "%WDIR%"=="%CD%" goto baseDirNotFound
set WDIR=%CD%
goto findBaseDir

:baseDirFound
set MAVEN_PROJECTBASEDIR=%WDIR%
cd "%EXEC_DIR%"
goto endDetectBaseDir

:baseDirNotFound
set MAVEN_PROJECTBASEDIR=%EXEC_DIR%
cd "%EXEC_DIR%"

:endDetectBaseDir

IF NOT EXIST "%MAVEN_PROJECTBASEDIR%\.mvn\jvm.config" goto endReadAdditionalConfig

@setlocal EnableExtensions EnableDelayedExpansion
for /F "usebackq delims=" %%a in ("%MAVEN_PROJECTBASEDIR%\.mvn\jvm.config") do set JVM_CONFIG_MAVEN_PROPS=!JVM_CONFIG_MAVEN_PROPS! %%a
@endlocal & set JVM_CONFIG_MAVEN_PROPS=%JVM_CONFIG_MAVEN_PROPS%

:endReadAdditionalConfig

SET MAVEN_JAVA_EXE="%JAVA_HOME%\bin\java.exe"
set WRAPPER_JAR="%MAVEN_PROJECTBASEDIR%\.mvn\wrapper\maven-wrapper.jar"
set WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain

set DOWNLOAD_URL="https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.1.0/maven-wrapper-3.1.0.jar"

FOR /F "usebackq tokens=1,2 delims==" %%A IN ("%MAVEN_PROJECTBASEDIR%\.mvn\wrapper\maven-wrapper.properties") DO (
    IF "%%A"=="wrapperUrl" SET DOWNLOAD_URL=%%B
)

@REM 扩展功能：允许自动从 Maven 中央仓库下载 maven-wrapper.jar
@REM 这使得在禁止提交二进制数据的项目中也能使用 maven 包装器。
if exist %WRAPPER_JAR% (
    if "%MVNW_VERBOSE%" == "true" (
        echo Found %WRAPPER_JAR%
    )
) else (
    if not "%MVNW_REPOURL%" == "" (
        SET DOWNLOAD_URL="%MVNW_REPOURL%/org/apache/maven/wrapper/maven-wrapper/3.1.0/maven-wrapper-3.1.0.jar"
    )
    if "%MVNW_VERBOSE%" == "true" (
        echo Couldn't find %WRAPPER_JAR%, downloading it ...
        echo Downloading from: %DOWNLOAD_URL%
    )

    powershell -Command "&{"^
		"$webclient = new-object System.Net.WebClient;"^
		"if (-not ([string]::IsNullOrEmpty('%MVNW_USERNAME%') -and [string]::IsNullOrEmpty('%MVNW_PASSWORD%'))) {"^
		"$webclient.Credentials = new-object System.Net.NetworkCredential('%MVNW_USERNAME%', '%MVNW_PASSWORD%');"^
		"}"^
		"[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $webclient.DownloadFile('%DOWNLOAD_URL%', '%WRAPPER_JAR%')"^
		"}"
    if "%MVNW_VERBOSE%" == "true" (
        echo Finished downloading %WRAPPER_JAR%
    )
)
@REM 扩展功能结束

@REM 提供一种“标准化”的方式来获取 CLI 参数，
@REM 使其同时适用于 Windows 与非 Windows 执行环境。
set MAVEN_CMD_LINE_ARGS=%*

%MAVEN_JAVA_EXE% ^
  %JVM_CONFIG_MAVEN_PROPS% ^
  %MAVEN_OPTS% ^
  %MAVEN_DEBUG_OPTS% ^
  -classpath %WRAPPER_JAR% ^
  "-Dmaven.multiModuleProjectDirectory=%MAVEN_PROJECTBASEDIR%" ^
  %WRAPPER_LAUNCHER% %MAVEN_CONFIG% %*
if ERRORLEVEL 1 goto error
goto end

:error
set ERROR_CODE=1

:end
@endlocal & set ERROR_CODE=%ERROR_CODE%

if not "%MAVEN_SKIP_RC%"=="" goto skipRcPost
@REM 检查后置脚本，分别尝试旧的 .bat 后缀和 .cmd 后缀各一次
if exist "%USERPROFILE%\mavenrc_post.bat" call "%USERPROFILE%\mavenrc_post.bat"
if exist "%USERPROFILE%\mavenrc_post.cmd" call "%USERPROFILE%\mavenrc_post.cmd"
:skipRcPost

@REM 若 MAVEN_BATCH_PAUSE 设为 'on'，则暂停脚本
if "%MAVEN_BATCH_PAUSE%"=="on" pause

if "%MAVEN_TERMINATE_CMD%"=="on" exit %ERROR_CODE%

cmd /C exit /B %ERROR_CODE%
