@echo off
setlocal EnableExtensions
title 同檐 · 寝室协作与聚会局域网版
pushd "%~dp0"
if errorlevel 1 goto folder_error
if not exist "server.cjs" goto missing_files
where.exe node.exe >nul 2>nul
if errorlevel 1 goto missing_node
node.exe -e "process.exit(Number(process.versions.node.split('.')[0]) >= 20 ? 0 : 1)"
if errorlevel 1 goto missing_node
node.exe server.cjs
set "tongyan_exit=%errorlevel%"
popd
if not "%tongyan_exit%"=="0" pause
exit /b %tongyan_exit%

:missing_node
echo 请先安装 Node.js 20 或更高版本，然后再双击运行此文件。
goto failed

:missing_files
echo 请先完整解压所有文件到同一文件夹后再运行。

:failed
popd

:folder_error
pause
exit /b 1
