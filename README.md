# antai_xiaozhi · 安泰小智（微信小程序）

> 门店房源协作 + 内容生产工具。
> 先读 [docs/00-启动文档.md](docs/00-启动文档.md)（环境/分工），再看 [docs/01-需求规格.md](docs/01-需求规格.md)（要做什么）。

**当前状态**：数据已收口到 MySQL 一个来源，前后端联调通过（21 项接口自测）。
**AppID**：wx1dbaa1916ac7f80a（个人主体）
**下一步**：截图解析 / AI 文案 / 海报（P0 后半段）

## 数据源铁律（2026-11-22 起）

1. **唯一真相源是 MySQL**，表结构只有 [schema.sql](server/src/main/resources/db/schema.sql) 一份。
2. 前端不存房源，`wx.setStorageSync` 只放 token 和当前成员。
3. 写入只有一条路：解析 → 确认入库 → `POST /api/listings`。
4. 状态词表只有一套（`ListingService.STATUSES`，数据库里存的就是这些中文值）。
5. 已删除：`InMemoryListingRepository`、`utils/store.js`、`utils/parse.js`、本地演示模式、多份旧的 schema/data SQL。

改造记录见 [docs/13-单数据源改造.md](docs/13-单数据源改造.md)。

## 怎么跑

```bash
# 1. 建库（会重建全部表，谨慎）
mysql -uroot -p < server/src/main/resources/db/schema.sql
mysql -uroot -p < server/src/main/resources/db/data.sql

# 2. 起后端（Java 17+，需 Maven）
cd server && mvn spring-boot:run          # http://127.0.0.1:8080

# 3. 微信开发者工具
#    导入本仓库根目录 → 详情 → 本地设置 → 勾选「不校验合法域名」
#    「我的 → 去登录」用测试账号（张三 mock_1）登录
```

没登录时所有列表都是空的，这是设计如此：数据都在服务器上。

## 已实现

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| 登录鉴权 | 可用 | wx.login → openid → JWT，member 表 |
| 房源池列表 | 可用 | SQL 分页/关键字/状态筛选，统计来自 `/api/listings/stats` |
| 文本解析录入 | 可用 | 规则 + DeepSeek 混合抽取，任务落 intake_task |
| 去重 | 可用 | CRM 编号 + 小区/座栋/单元/房号，唯一索引兜底 |
| 详情/协作 | 可用 | 改状态、记带看、写评价、软删除，全部写库 |
| 创作空间 | 可用 | 4 种文风模板拼接（数据来自接口） |
| AI 文案 | 后端可用 | POST /api/copywriting，DeepSeek 生成，已实测 |
| 批量海报 | 可用 | POST /api/posters/render 服务端直出 PNG（≤12 条），小程序保存相册 |
| 截图解析 | 未接 | 需要多模态模型 |
| 客户 / 待办 / 热力图 | 占位 | P1、P2 |

## 接口（已实现）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | /api/auth/login | code 换 token（mock 模式可传 `mock:mock_1`） |
| GET | /api/auth/me | 当前成员 |
| POST | /api/intake | 文本/链接解析，返回 taskId + draft |
| GET | /api/intake/{taskId} | 查解析任务 |
| GET | /api/listings | 列表（keyword / status / page / size） |
| GET | /api/listings/stats | 总数 / 公盘数 / 带看总数 |
| GET | /api/listings/{id} | 详情 |
| POST | /api/listings | 确认入库（幂等 reqId + 必填 taskId） |
| PUT | /api/listings/{id}/status | 改状态 |
| GET/POST | /api/listings/{id}/visits | 带看记录 |
| GET/POST | /api/listings/{id}/comments | 评价 / 客户反馈 |
| DELETE | /api/listings/{id} | 软删除 |

## 文档

| 文件 | 内容 |
| --- | --- |
| docs/00 | 环境现状、工具、分工、省 token 协议 |
| docs/01 | 需求与字段字典 |
| docs/02 | 技术方案 |
| docs/03 | 目标态数据与接口（含未实现部分） |
| docs/04 | 页面与里程碑 |
| docs/05 | 学习与协作设定 |
| docs/06 ~ 12 | 各功能实现笔记（教学向） |
| docs/13 | **单数据源改造记录** |
| docs/14 | 海报方案：通义万相接法、批量设计、文案接口、已实现边界 |

## 一句话边界

不做 CRM 全量、不爬平台数据、不做客户端、不做支付；AI 只做解析与文案，关键字段必须人工确认。
