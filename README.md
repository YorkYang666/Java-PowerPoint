# Java-PowerPoint

东北大学 Java 大作业。项目使用 Swing 和 Java2D 实现桌面幻灯片编辑器。当前原型支持新建文稿、添加空白页和切换页面。

## 本地编译与运行

在项目根目录打开 PowerShell，使用 JDK 17 或更新版本执行以下命令。项目无需第三方依赖。

```powershell
javac -encoding UTF-8 --release 17 -sourcepath src -d bin src/App.java
java -cp bin App
```

## 页面操作

- 启动时会打开一份包含一张空白页的文稿。
- 点击「添加空白页」或按 `Ctrl+M`，在当前页后插入一页并跳到该页。
- 点击左侧缩略图、工具栏的「上一页」「下一页」，或按 `Alt+←` 和 `Alt+→` 切页。
- 点击「新建文稿」或按 `Ctrl+N`，回到一份新的单页文稿。有改动时会先确认。

## 代码结构

- `src/App.java` 在 Swing 事件分派线程上启动窗口。
- `src/slides/model/` 保存文稿、页面顺序和各页的元素。每页采用 `960 × 540` 的逻辑坐标。
- `src/slides/ui/` 提供菜单、工具栏、页列表和画布。缩略图与主画布用同一套绘制逻辑。
