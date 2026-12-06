# 交接：antai-redesign → 微信原生小程序（跟项目一样）

> 给写代码的模型看：照这份把设计稿做成真页面。设计稿就是源码——每屏一个 HTML，样式在 tokens.css 等样式表里；元素上的行内 `style="…"` 多半是用户在工作台里手调的，值以它为准（做成组件时并进组件的样式）。先读源文件（现在的，别照你之前写过的内容），截图只用来对照，别凭截图猜数值。

## 做什么

- 设计目录：`D:\IDEA_projects\antai_xiaozhi\design\antai-redesign`（8 屏，miniprogram 375×812）
- 做到：`D:\IDEA_projects\antai_xiaozhi`（现有项目 antai_xiaozhi：微信原生小程序，没有 package.json）
- 框架：微信原生小程序（跟项目一样）
- 生成时间：2026-12-05 19:42（UTC+8）

## 小程序要点

- 尺寸换成 rpx：设计稿 1px = 2rpx（整屏宽 750rpx）。
- 设计稿顶上画的状态栏不用做，微信自带；右上角的胶囊也是微信画的。导航栏用 miniprogram/app.json / 页面 json 里的默认导航栏，或 `navigationStyle: custom` 自己画——自己画时状态栏高用 `wx.getWindowInfo().statusBarHeight`、导航栏高度和右边让开的宽度按 `wx.getMenuButtonBoundingClientRect()` 算（设计稿的 44 / 88 / 101px 只是预览手机的）。顶栏是深色的（预览里胶囊是白的），页面配置写 `navigationBarTextStyle: white`。
- 底部标签栏写进 `miniprogram/app.json` 的 `tabBar`（样式特殊就用自定义 tabBar），底部留出安全区 `env(safe-area-inset-bottom)`。

## 做成原生小程序

- 页面：每屏一个目录 `miniprogram/pages/<名字>/`，四个文件 `<名字>.wxml / .wxss / .js / .json`，在 `miniprogram/app.json` 的 `pages` 里登记（第一项是首页）；公共样式写 `miniprogram/app.wxss`。下面表里的「页面路径」就是要登记的。
- HTML 换成 WXML：`div` → `view`，文字 → `text`，`img` → `image`（照设计的裁切写 `mode`），点击 `bindtap`，列表 `wx:for`，条件 `wx:if`；跳转 `wx.navigateTo`（标签页 `wx.switchTab`）；页面数据放 `Page({ data })`，用 `this.setData` 改。设计稿里的脚本照这个改写。
- 设计变量写在 `miniprogram/app.wxss` 的 `page { … }` 上（WXSS 没有 `:root`），各页用 `var(--…)`。
- WXSS 只用常见的选择器（class、id、标签、后代 / 子代、`::before` / `::after`）；`*` 通配、属性选择器、`:hover` 别用——按下的样式用组件的 `hover-class`。

## 屏幕和页面

| 屏 | 设计文件 | 页面路径 | 截图（handoff/shots/） | 跳到 |
| --- | --- | --- | --- | --- |
| 安泰小智 · 房源池 | home.html | `pages/index/index` | home-1.jpg、home-2.jpg | intake、chat、create、customer、me |
| 安泰小智 · 创作 | create.html | `pages/create/create` | create-1.jpg | home、customer、me |
| 安泰小智 · 客户 | customer.html | `pages/customer/customer` | customer-1.jpg、customer-2.jpg | home、create、me |
| 安泰小智 · 个人 | me.html | `pages/me/me` | me-1.jpg | home、create、customer |
| 小智 · 安泰小智 | chat.html | `pages/chat/chat` | chat-1.jpg | home |
| 操作确认卡 · 组件样张 | actions.html | `pages/actions/actions` | actions-1.jpg、actions-2.jpg | — |
| 录入房源 · 安泰小智 | intake.html | `pages/intake/intake` | intake-1.jpg | home |
| 登录 · 安泰小智 | login.html | `pages/login/login` | login-1.jpg | home |

## 设计变量

`tokens.css` 里 25 个变量（颜色 15 个：`--bg: #F7F1E9`、`--surface: #FFFFFF`、`--surface-2: #FFFBF7`、`--ink: #211915`、`--ink-2: #4A3D35`、`--muted: #6D6157`、`--faint: #746454`、`--line: #EDE1D4`、`--line-strong: #E0CFBD`、`--red: #C1121F` …）。

- 把 tokens.css 里的变量搬进 `miniprogram/app.wxss`的 `page { … }`（小程序没有 `:root`）；组件样式里一律用 `var(--…)`，别写死色值、字号。

## 几屏共用的部分（做成组件）

- `.brand`：5 屏都有（home、create、customer、me、login）→ `Brand` 组件
- `.topbar`：5 屏都有（home、create、customer、me、login）→ `Topbar` 组件
- `.bg-photo`：4 屏都有（home、create、customer、me）→ `BgPhoto` 组件
- `.screen`：4 屏都有（home、create、customer、me）→ `Screen` 组件
- `.tab`：4 屏都有（home、create、customer、me）→ `Tab` 组件
- `.tabbar`：4 屏都有（home、create、customer、me）→ `Tabbar` 组件
- `.tabs`：4 屏都有（home、create、customer、me）→ `Tabs` 组件
- `.title-row`：4 屏都有（home、create、customer、me）→ `TitleRow` 组件
- `.ghost`：3 屏都有（chat、actions、intake）→ `Ghost` 组件
- `.primary`：3 屏都有（chat、actions、intake）→ `Primary` 组件
- `.a-actions`：2 屏都有（chat、actions）→ `AActions` 组件
- `.a-btn`：2 屏都有（chat、actions）→ `ABtn` 组件
- `.a-in`：2 屏都有（chat、actions）→ `AIn` 组件
- `.action`：2 屏都有（chat、actions）→ `Action` 组件
- `icons.svg`：25 个图标（<symbol id>）→ 小程序的模板里不能直接写 `<svg>`，本地 .svg 文件用 `<image>` 显示也不是每个版本都稳：导出成 PNG（3 倍图）用 `<image>`，或者把 SVG 写成 `data:image/svg+xml` 放进 `background-image`（要换颜色就改里面的 fill），或做成图标字体

## 交互和状态

- home.html：1 段脚本（改成框架里的状态和事件）
- create.html：1 段脚本（改成框架里的状态和事件）
- customer.html：1 段脚本（改成框架里的状态和事件）
- me.html：1 段脚本（改成框架里的状态和事件）
- chat.html：1 个输入控件（做成受控组件、加校验和出错状态）
- intake.html：1 个输入控件（做成受控组件、加校验和出错状态）
- login.html：1 个输入控件（做成受控组件、加校验和出错状态）
- home.html 有 2 个状态：`default`（首页）·默认；`recording`（录音中），样式 5 处。是同一个页面的几种样子：做成一个组件 + 状态（如 `status: 'default' | 'recording'`），按 `[data-state="…"]` 那几条样式显示 / 隐藏，别拆成几个页面；会切状态的链接：home.html → recording、chat.html → voice。
- create.html 有 2 个状态：`copy`·默认；`poster`。是同一个页面的几种样子：做成一个组件 + 状态（如 `status: 'copy' | 'poster'`），按 `[data-state="…"]` 那几条样式显示 / 隐藏，别拆成几个页面。
- chat.html 有 6 个状态：`action`（操作确认）·默认，样式 2 处；`query`（查询结果），样式 1 处；`done`（执行回执），样式 1 处；`empty`（空对话），样式 2 处；`voice`（语音已发送），样式 1 处；`copy`（文案），样式 1 处。是同一个页面的几种样子：做成一个组件 + 状态（如 `status: 'action' | 'query' | 'done' | 'empty' | 'voice' | 'copy'`），按 `[data-state="…"]` 那几条样式显示 / 隐藏，别拆成几个页面；会切状态的链接：chat.html → query、chat.html → action、chat.html → copy、chat.html → done。
- intake.html 有 2 个状态：`paste`（粘贴文本）·默认；`parsed`（字段确认），样式 5 处。是同一个页面的几种样子：做成一个组件 + 状态（如 `status: 'paste' | 'parsed'`），按 `[data-state="…"]` 那几条样式显示 / 隐藏，别拆成几个页面；会切状态的链接：intake.html → parsed。
- 悬停 / 聚焦 / 按下的样式 37 处：照搬，别丢。

## 图片和字体

- `assets/ai-photo-hotel-01.jpg`、`assets/ai-photo-hotel-02.jpg`、`assets/ai-photo-hotel-03.jpg`、`assets/ai-photo-hotel-04.jpg`、`assets/ai-photo-hotel-05.jpg`、`assets/ai-photo-hotel-06.jpg`、`assets/ai-photo-hotel-07.jpg`、`assets/ai-photo-hotel-08.jpg`、`assets/bg-community.jpg`、`dsh-fonts/noto-sans-sc.woff2`、`dsh-fonts/noto-serif-sc.woff2`：照原样复制进项目的静态资源目录（`miniprogram/images/` 之类）
- 文件名带 `ai-photo-` 的 8 张是 AI 生成的示意图：先照常接上，做完提醒用户上线前换成真实照片。
- `dsh-fonts/` 里的 2 款是设计台字体库的字体（SIL OFL 1.1，可商用；中文只裁了常用 6763 字的网页版）：先照原样接上（样式里的 @font-face 跟着搬，路径按新位置改），提醒用户上线前可以换官方完整版：思源黑体（https://fonts.google.com/noto/specimen/Noto+Sans+SC）；思源宋体（https://fonts.google.com/noto/specimen/Noto+Serif+SC）。
- 小程序主包不能超过 2MB：大图放服务器用网址；字体文件要用 `wx.loadFontFace` 从网址加载，加载不了就用系统字体。

## 做法和验收

1. 搭骨架：在现有项目里加页面：放进 `miniprogram/pages/`，登记进 `miniprogram/app.json`（看清它现有的目录结构、写法、组件库再动手）；tokens.css 里的变量搬进全局样式的 `page { }`。
2. 一屏一个页面，照上面的表登记页面路径；先抽几屏共用的组件（做成自定义组件，放 `components/`），再拼页面。
3. 结构、文案、数字、图标照设计稿的 HTML 搬（标签换成 WXML 的组件）；class 名可以改成项目的习惯，样式值（间距、字号、颜色、圆角、阴影）一律用设计变量，尺寸按上面换成 rpx。
4. 每做完一屏：原生小程序在浏览器里跑不起来，`compare_design` 比不了——让用户用微信开发者工具「导入项目」打开这个目录（没有 AppID 就用测试号 / 游客模式）看这一屏，截图发回来，和 handoff/shots/ 里的截图对照着改。
5. 全部做完：告诉用户做了哪些页面、在微信开发者工具里导入哪个目录、还有哪里和设计稿不一样。

别做：改设计（配色、文案、布局）、加设计稿里没有的功能、引入新的 UI 组件库（项目已经在用的除外）。
