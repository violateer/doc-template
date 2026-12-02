<p align="center">
  <img src="./docs/public/logo.svg" width="96" height="96" alt="Vio Doc Template">
</p>

<h1 align="center">Vio Doc Template</h1>

<p align="center">让 <code>.docx</code> / <code>.xlsx</code> 变成会自己填数的模板</p>

<p align="center">
  <a href="https://violateer.github.io/doc-template/"><b>📖 阅读文档站</b></a>
  &nbsp;·&nbsp;
  <a href="http://www.violateer.top:9150/doc-template"><b>🚀 打开在线演示</b></a>
</p>

<p align="center">
  <code>JDK 17+</code> &nbsp;·&nbsp; <code>Spring Boot 3.x / 4.x</code> &nbsp;·&nbsp; <code>Apache-2.0</code> &nbsp;·&nbsp; <code>v0.3.1</code>
</p>

---

面向 Spring Boot 3 / 4、Java 17 与 Vue 3 + Naive UI 的可复用文档模板引擎工程。

Starter 的静态管理界面随 JAR 发布，宿主前端可以通过 iframe 打开；REST API 的认证是可插拔的（无认证 / 宿主已有认证体系桥接进来），模块不另建登录系统，也不做权限码校验。

## ✨ 能做什么

- 🧾 **模板管理**：上传 `.docx` / `.xlsx`，多版本、预览、下载、删除时同步清理云存储
- 🪄 **从填好的文档生成模板**：给一份已经写好内容的文档，自动识别哪些是变量、落笔成模板并建好数据块；计划可以由大模型出（默认关闭），也可以手写
- 🔤 **占位符渲染**：`${key}` / `{{key}}`、默认值、点号取嵌套值、转换链
- 🔁 **明细行循环**：表格行、表格区域、段落块，支持区域嵌套与 `where` 过滤
- 🧱 **动态列**：列数由数据决定，模板里只留位置，样式照搬标记格
- 🗃 **三种数据源**：Java Provider / HTTP API / SQL（不推荐），表单化配置
- 🖼 **图片与二维码字段**：取到的 URL、Base64 直接渲染成图
- 🔄 **字段值转换与字典**：日期、千分位、脱敏、`0/1` → 是/否，不用改 SQL
- 📄 **内置 PDF 导出**：不依赖 Office / LibreOffice / WPS
- 🔐 **可插拔认证**：`none` / `custom` 两档，只识别「当前调用方是谁」，不涉及权限码
- 🖥 **内嵌管理页**：Vue 3 + Naive UI，产物随 Starter JAR 发布，iframe 即可打开

## 📦 使用前提

Starter 与任何业务框架、认证框架、权限体系都无关，也不要求宿主使用特定 ORM。只要满足下面四条就能直接用：

| 条件 | 说明 |
| --- | --- |
| ☕ JDK 17+ | 编译目标 `release=17` |
| 🍃 Spring Boot 3.x 或 4.x | Servlet Web 应用；自动装配同时兼容两代 Boot 的包路径，WebFlux 不支持 |
| 🗄 一个 `DataSource` Bean | 任何连接池都行；不配 `doc-template.datasource` 时复用宿主的 |
| 💾 数据库 | MySQL 8 / MariaDB / PostgreSQL 12+ / SQL Server 2016+ / Oracle 12c+ 可自动建表；其他库需自行执行建表 DDL |

不需要的东西：不需要任何 ORM（MyBatis / MyBatis-Plus / JPA 用不用、什么版本都不影响）、不需要任何认证框架、不需要权限码或菜单表、不需要前端构建环境、不需要 Office / LibreOffice / WPS。

引入依赖后自动生效，无需 `@EnableXxx`：

```xml
<dependency>
  <groupId>io.github.violateer</groupId>
  <artifactId>doc-template-spring-boot-starter</artifactId>
  <version>0.3.1</version>
</dependency>
```

> 💡 Starter 的 classpath 需求只有 Spring Web、Spring JDBC、一个 `DataSource`，以及宿主自己声明的数据库驱动：不传递任何 ORM 依赖，不传递任何数据库驱动，也不传递 JSqlParser（SQL 校验用的那份被重定位进自己的包内）。所以宿主用不用 MyBatis-Plus、用哪个版本，都不会和这个模块互相影响。

## 🗂 工程结构

- `backend/doc-template-core`：业务 Provider SPI（`DocumentDataProvider`），零依赖。
- `backend/doc-template-spring-boot-starter`：模板、版本、数据块、生成记录 API，文件上传/下载，可插拔认证，Starter 静态页面与建表脚本。
- `backend/doc-template-example`：独立示例应用，连真实数据库并自动建表，并提供仅供本地示例使用的 `/demo/login`。
- `frontend/doc-template-ui`：内嵌管理页源码（Vue 3 + Naive UI）。`vite build` 的输出目录直接指向 Starter 的 `META-INF/resources/doc-template/`，产物随 JAR 发布。
- `integration/README.md`：宿主集成、认证接入与代理说明。

发布物只有 `doc-template-core` 与 `doc-template-spring-boot-starter`：`backend/doc-template-example` 是作者自用的示例宿主，**不在包范围内**；`frontend/doc-template-ui` 是内嵌管理页的源码，**产物随 Starter JAR 发布**，源码本身不单独发包。各版本的能力变化见 [CHANGELOG.md](./CHANGELOG.md)。

## 🗄 数据持久层

六张元数据表的读写全部走 Spring JDBC（`JdbcTemplate` + 手写 SQL），不引入任何 ORM：SQL 与行映射都在 `io.github.violateer.doctemplate.starter.repository` 下，分页用 `COUNT` + `LIMIT/OFFSET` 自己算，不依赖任何分页插件。建表、缺表检测同样走 Spring JDBC。

这样做的好处是宿主零要求：只要容器里有一个 `DataSource`，宿主用不用 MyBatis-Plus、版本是 3.5.x 还是别的，都不会和这个模块互相干扰。Starter 始终绑定自己解析出的数据源（宿主主库，或 `doc-template.datasource.url` 指定的独立库），不会碰宿主的数据访问层。

## 🧰 序列化与工具库

JSON 序列化统一使用 Jackson（Spring 官方内置），**不引入 Fastjson**。实体转 Map、参数解析都走 `support/DocTemplateJson`：

- 输出使用 `SNAKE_CASE` 命名，与前端字段一致；
- `LocalDateTime` 固定序列化为 `yyyy-MM-dd HH:mm:ss` 字符串，不会退化成 `[2026,10,27,11,23,9]` 这种时间戳数组；
- 需要定制时可通过 `DocTemplateJson.mapper()` 拿到同一个 `ObjectMapper`。

通用工具方法使用 [Hutool](https://hutool.cn/)（`hutool-core` + `hutool-crypto`），判空、摘要、文件名解析等都走它：

| 场景 | 使用的方法 |
| --- | --- |
| 字符串判空/默认值/去斜杠 | `StrUtil.isBlank`、`StrUtil.blankToDefault`、`StrUtil.strip` |
| 文件扩展名、文件名、读取 | `FileNameUtil.extName`、`FileUtil.getName`、`FileUtil.readBytes` |
| 对象唯一键 | `IdUtil.fastSimpleUUID` |
| 文件摘要 | `DigestUtil.sha256Hex` |
| 类型转换 | `Convert.toStr`、`Convert.toInt` |
| 异常信息提取 | `ExceptionUtil.getRootCauseMessage` |

## 🛠 后端构建

需要 JDK 17+、Maven 3.8+。

```bash
cd backend
mvn clean package
```

本地示例启动（example 不自带内存库，必须带 `dev` 或 `local`；dev 需要先设好 `DOC_DB_*` / `DOC_S3_*` 环境变量）：

```bash
mvn -pl doc-template-example -am spring-boot:run -Dspring-boot.run.profiles=local
```

打开 `http://localhost:9150/doc-template/`。示例默认开启认证，首次访问会跳到 `/demo/login.html`；该演示登录只用于 example 模块，切勿复制到生产宿主。

检查 Provider：`GET /api/doc-template/system/providers`。

## 🎨 前端构建并嵌入 Starter

内嵌管理页的源码在 `frontend/doc-template-ui`，构建产物直接写进 Starter。需要 Node.js 20+、pnpm 9+。在仓库根目录 `frontend` 执行：

```bash
pnpm install
pnpm --filter doc-template-frontend-ui build
```

Vite 会把构建产物输出到 Starter 的 `src/main/resources/META-INF/resources/doc-template/`。随后重新执行 `mvn clean package`，静态前端就会打进 Starter JAR。Starter 里只有这一份构建产物，没有手写的静态兜底页。

## 🔌 API

- `GET/POST /api/doc-template/templates`
  - `GET` 不带 `page` 时返回完整数组；带 `page` 时返回 `{records,total,page,size,pages}`，支持 `size`（默认 20，上限 200）、`keyword`（模板名称 / 编码）、`status`
- `GET /api/doc-template/templates/stats`：模板总览统计 `{total,enabled,uploaded}`，供列表页统计卡片使用（不受分页影响）
- `GET/PUT/DELETE /api/doc-template/templates/{id}`
- `POST /api/doc-template/templates/batch-delete`：批量删除模板，请求体 `{"ids":[1,2,3]}`（上限 200 条）。逐条删、单条失败不影响其他条，返回 `{deleted, failed:[{id,message}]}`
- `POST /api/doc-template/templates/{id}/file`
- `GET /api/doc-template/templates/{id}/versions`
- `DELETE /api/doc-template/templates/{id}/versions/{versionId}`
- `GET /api/doc-template/templates/versions/{versionId}/download`
- `GET /api/doc-template/templates/versions/{versionId}/preview`
- `GET /api/doc-template/templates/{id}/placeholders`
- `GET /api/doc-template/templates/{id}/snapshot`：当前版本的结构快照（段落、表格、单元格坐标与文字），坐标一律 0 起始
- `POST /api/doc-template/templates/{id}/annotate/check`：只校验不落库——落笔 + 生成模拟 SQL + 渲染一次，返回 `{ok, blocks, placeholders, unbound, warnings}`
- `POST /api/doc-template/templates/{id}/annotate/preview?mode=template`：下载预览，`mode=template` 看落笔后的标记，默认看模拟数据的渲染效果
- `POST /api/doc-template/templates/{id}/annotate`：自检通过后写新版本并按计划建数据块
- `GET /api/doc-template/ai/status`：模型是否可用、用的哪个模型、最多试几次（不含地址与密钥）
- `POST /api/doc-template/templates/{id}/ai/plan`：让模型读快照出计划并自检，请求体 `{"hint":"补充要求（可选）"}`
- `POST /api/doc-template/ai/imports`：新建 AI 导入任务并立即开始分析（multipart：文件 + 模板名 + 编码 + 补充要求），只建任务不建模板
- `GET /api/doc-template/ai/imports`、`GET /api/doc-template/ai/imports/{id}`：任务分页列表 / 详情（状态、阶段、失败原因、思维链）
- `GET /api/doc-template/ai/imports/{id}/preview`、`/file`：预览 / 下载上传的原文件
- `POST /api/doc-template/ai/imports/{id}/cancel`：取消；`DELETE` 删除任务（执行中的不可删，已生成的模板保留）
- `POST /api/doc-template/ai/imports/{id}/rerun`：重新分析，清掉上一次结果与思维链再跑一遍；已生成模板的结果写回原模板
- `POST /api/doc-template/ai/imports/batch-delete`：批量删除导入任务，请求体与返回结构同模板的批量删除
- `POST /api/doc-template/templates/{id}/generate`
- `GET/POST /api/doc-template/data-blocks?templateId={id}`
- `POST /api/doc-template/data-blocks/preview`：按请求里的配置跑一次取数（不落库），返回 `{ok,data|error,elapsed_ms}`
- `PUT/DELETE /api/doc-template/data-blocks/{id}`
- `POST /api/doc-template/data-blocks/batch-delete`：批量删除数据块，请求体与返回结构同模板的批量删除
- `GET /api/doc-template/dicts?keyword=`：字典主表列表（每行带 `item_count`），`POST` 新增、`PUT/DELETE /{id}` 修改 / 删除（连带子表）
- `GET/POST /api/doc-template/dicts/{id}/items`：字典项（子表）列表 / 新增；`GET` 不带 `page` 时返回完整数组，带 `page` 时返回 `{records,total,page,size,pages}`（支持 `size`，默认 20，上限 200）；`PUT/DELETE /api/doc-template/dicts/items/{itemId}` 改 / 删单条
- `POST /api/doc-template/dicts/batch-delete`、`POST /api/doc-template/dicts/items/batch-delete`：两张表各自的批量删除
- `GET/POST /api/doc-template/generate-records`
  - `GET` 不带 `page` 时返回完整数组；带 `page` 时返回 `{records,total,page,size,pages}`，支持 `size`（默认 20，上限 200）、`keyword`（记录号 / 生成人 / 失败说明 / 模板名称）、`status`
- `GET /api/doc-template/generate-records/{id}/file`
- `GET /api/doc-template/generate-records/{id}/preview`
- `DELETE /api/doc-template/generate-records/{id}`
- `POST /api/doc-template/generate-records/batch-delete`：批量删除生成记录，请求体与返回结构同模板的批量删除
- `GET /api/doc-template/system/providers`
- `GET /api/doc-template/system/converters`：可用的字段值转换器编码（内置 + 宿主注册）
- `GET /api/doc-template/system/version`：当前运行的 Starter 版本号（`{"version":"0.3.1"}`，读不到时为空）

认证接入见 `integration/README.md`。默认启动时会检测文档模板所需的六张表；若存在缺失，则自动执行对应数据库建表脚本（MySQL / MariaDB / PostgreSQL / SQL Server / Oracle），不会删除已有数据。

## 🧪 模拟生成与文件预览

模板文件里能写哪些标记、怎么写，见下文「模板标记写法」一节；这一节只说明生成流程。

- 🎯 管理界面「模拟生成」的定位是「**按配置跑一遍**」：右侧按 `sort_order` 列出该模板的数据块（编码、类型、SQL/URL/Provider 摘要、需要哪些参数、是否启用），点「开始生成」时后端就按这个顺序真正执行它们，结果直接填进模板占位符。
- 📥 左侧的「数据源参数（JSON）」只用来**给数据源传参**：键名对应参数映射里 `$request.xxx` 的 `xxx`（例如 SQL 里的 `:reportNo`）。模板占位符由数据块结果自动填充，不需要写在这里。
- ⚠️ 数据块需要的参数没填时，弹窗会提前用黄色提示列出缺哪些键，避免 SQL 拿 null 查出 0 条却看不出原因。
- 🧩 模板里不由数据块提供的占位符（普通 `${key}`），仍然可以在同一个 JSON 里直接给值，`补齐参数` 按钮会把这两类键一次性补上。
- 🧾 弹窗底部的「接口调用」区块给出这次等价的 HTTP 调用：完整请求地址（`POST {origin}/api/doc-template/templates/{id}/generate`）、请求头、请求体，点「开始生成」后还会显示真实响应；下面还有 curl、JavaScript、Java、Python 四种语言的调用示例，可整段拿去用，直接搬到不内嵌管理页的其他项目里。宿主启用了认证时，调用方需要带上自己的身份凭证。
- 💾 生成结果写入存储（`templates/...` 同级 `generated/...` 前缀），并在 `doc_template_generate_record` 中留下 `SUCCESS`/`FAILED` 记录与失败原因。
- 👀 文件预览走 `/preview` 接口（`Content-Disposition: inline`），管理界面用 docx-preview / SheetJS 在浏览器内渲染 DOCX、XLSX，PDF 直接内嵌。
- 🧹 删除模板、删除版本、删除生成记录都会同步删除对象存储中的文件，不会遗留孤儿对象。
- 📑 列表页（模板管理、生成记录）都是**服务端分页**：模板默认每页 10 条、生成记录默认每页 20 条，可选 10/20/50/100，关键字与状态过滤都在后端完成，切换过滤条件回到第 1 页，删空当前页会自动退回上一页。
- 📐 页面整体不滚动：`html/body` 与侧边栏、顶栏都是固定高度，列表卡片用 flex 撑满剩余空间，表格通过 `flex-height` 在卡片内部滚动（表头和分页器保持可见）。

### 📄 PDF 导出

PDF 由内置引擎直接生成，**不需要安装 Office、LibreOffice 或 WPS**，也没有额外的命令行依赖。转换使用开源组件 [MiniPdf](https://github.com/mini-software/MiniPdf)（Apache-2.0，纯 Java，Maven 坐标 `io.github.mini-software:minipdf`），它基于 POI + PDFBox 自行排版，支持 DOCX / XLSX / PPTX。

PDF 转换要求 POI 5.x，Starter 已自带 5.4.1。宿主把 POI 锁在 4.x 时只有 PDF 导出不可用：启动日志会指出当前版本，导出 PDF 的那次生成会失败并在生成记录里写明原因（这次不产出任何文件），生成 DOCX / XLSX 不受影响。

PDF 标准字体不含中文字形，因此 Starter 在首次导出时会自动从系统里挑一个中文字体注册给转换引擎（Windows 依次尝试 `simhei.ttf`、`Deng.ttf`、`msyh.ttc`、`simsun.ttc`；macOS / Linux 依次尝试宋体、苹方、文泉驿、Noto CJK）。如需指定字体：

```yaml
doc-template:
  pdf-font: C:/Windows/Fonts/simhei.ttf   # 可选，留空自动探测
  pdf-font-name: SimHei                   # 可选，字体族名，默认取文件名
```

> 🐳 容器化部署时请确保镜像内存在上述任一字体文件（例如把 `simhei.ttf` 一起打进镜像），否则中文会缺字。
>
> 📌 MiniPdf 面向实用文档转换，并非完整的 Office 版式兼容实现：常规段落、表格、图片能较好还原，极复杂的版式（文本框叠放、艺术字等）可能与 Word 略有差异。

导出前还会做两处处理，让 PDF 尽量和原文件一致：

- **DOCX 保留样式**：字号、加粗、对齐、颜色、图片、页眉页脚都按原文件保留，与文档里有没有表格无关；纸张尺寸按 DOCX 里的 `sectPr` 还原（A4 / A3 / 自定义 / 横向）。
- **XLSX 跳过空 sheet**：工作簿里留着但完全没有内容的 sheet（无单元格值、无合并区域、无图片）不会出现在 PDF 里，不会多出空白页；至少保留一个 sheet，处理失败时按原文件转换，不影响导出。

## 🏷 模板标记写法

模板文件就是普通的 `.docx` / `.xlsx`，标记直接写在文档里，生成时由内置渲染器替换。两种模板共用一套标记语法，区别只在「能写在哪里」。

### 🔤 通用占位符

| 写法 | 含义 | 示例 |
| --- | --- | --- |
| `${key}` | 取参数 `key` 的值 | `${report_no}` → `QC2026001` |
| `{{key}}` | 同上，两种写法完全等价 | `{{report_no}}` |
| `${key:默认值}` | 取不到值（键不存在或值为 `null`）时用默认值 | `${inspector:未填写}` |
| `${key\|type:参数}` | 值转换：日期格式化、千分位、字典换名… | `${amount\|number:2}` → `12,345.00` |
| `${a.b.c}` | 按点号逐级取嵌套值 | `${customer.name}` |
| `${块编码.字段}` | 取数据块结果（数据块以块编码做命名空间） | `${report.product_name}` |

- 花括号内的空格会被忽略，`${ report_no }` 与 `${report_no}` 等价。
- 键名**严格区分大小写**：模板写 `${Report_No}` 匹配不到参数里的 `report_no`（取不到就按默认值或空串输出）。
- 默认值只在「键不存在」或「值为 `null`」时生效；值本身是空串时按空串输出，不会用默认值。
- 值的渲染规则：`null` → 默认值或空串；数字去掉多余的 0（`1.50` → `1.5`、`2.0` → `2`）；对象 / 数组输出成 JSON 字符串。
- 转换链写在默认值之后、用 `|` 分隔，可串联：`${amount:0|number:2}`、`${status|dict(order_status)}`。

### 🔁 明细行循环

数组通常来自 `single: false` 的数据块，用 `{{#each 数组}}` 标记重复（也接受 `${#each 数组}`，推荐前者）：

| 位置 | 写法 | 行为 |
| --- | --- | --- |
| DOCX 表格行 | 行首格写 `{{#each items}}`、行尾格写 `{{/each}}` | 整行按数组重复；块名标在行上，中间的格子不用写块前缀 |
| DOCX 表格区域 | `{{#each items}}` / `{{/each}}` 各独占一行 | 两行之间的**所有行**整体重复 |
| DOCX 段落块 | `{{#each items}}` 独占一段、`{{/each}}` 独占一段 | 两段之间的段落整体重复 |
| XLSX 行 | 行首格写 `{{#each items}}`、行尾格写 `{{/each}}` | 整行复制（值 + 样式），向下插入 |
| XLSX 区域 | `{{#each items}}` / `{{/each}}` 各独占一行 | 之间的行整体重复 |

**两个标记必须成对**：少写或多写 `{{/each}}` 都会在生成时报错并指出第几行（段落块是第几段）。

**关键字不区分大小写**：`{{#Each items}}`、`{{#EACH items}}`、`{{/EACH}}`、`WHERE` / `MERGE=` / `BY=` 都认（Word 的「句首字母大写」会悄悄改掉首字母）。但**只有标记却没被识别**时会直接报错——缺数组名的 `{{#each}}`、拼错的 `{{#eac items}}` 不会再被原样印在文档上；混在文字里当例子讲的标记不受影响。

数组表达式支持点号路径，例如 `{{#each report.items}}`。

循环体内取当前项：

- `${product_name}` 直接取当前项的字段，**当前项优先于外层参数**；
- `${item.product_name}` 等价写法，字段名与外层参数重名时用它更安全；
- 一行里字段多时，`{{#each items}}` 写在行首格、`{{/each}}` 写在行尾格，块名就标在行上，中间的格子只写 `${字段}`；
- 数组为空（或值为 `null`）时：表格行 / Excel 行整行删除，段落块整块清空；
- 数组变量**根本不存在**时直接判定生成失败，错误信息会列出当前可用的参数，避免「行莫名其妙没了」却查不出原因。

限制：段落块循环只处理段落，跨表格的块循环不支持；Excel 行循环不复制合并单元格。

循环体里的字段也可以声明成图片字段或二维码字段（见下文「图片字段」一节），明细行里的图片会逐行渲染。

#### 🧱 动态列：列由数据决定

有些表格的列数本身就不固定（检验项几条、规格几档由数据决定）。这种表格用 `{{#columns 块编码 角色}}`，
列定义由数据源给（见下文「动态列数据源」一节），模板里只留位置：

```
表头行： | 序号 | {{#columns items header}} | 备注 |
数据行： | {{#each items}}${no} | {{#columns items data}} | ${rm}{{/each}} |
合计行： | 合计 | {{#columns items span}} |      |
```

**角色必须写**：`header` 表头行、`data` 数据行、`span` 整格横向盖住列区。表头行和数据行的标记只有角色不同，
写明了一眼就知道哪行是哪个，读模板不用再对照文档数行号。

数据行的行首行尾还可以再写一对 `{{#each 块}}` / `{{/each}}`，把「这一行取自哪个数据块」也标在行上，
中间的格子就不用逐个写 `${块.字段}` 前缀。这对标记只做校验（块编码要和 `{{#columns}}` 一致），
真正驱动循环的是 `data` 角色，展开时会被清掉，不会展开两遍。

列标题**不是数据里的字段**：「样品 1#」这类文字来自列源返回的 `label`，行数据里并没有这个字段。
列源每一项说清两件事 —— 这一列叫什么（`label`）、取行数据里的哪个字段（`field`），
渲染时第 i 个动态格：表头行填 `label`，数据行填 `${field}`。

| 角色 | 用在哪 | 展开成什么 |
| --- | --- | --- |
| `header` | 表头行，可以写多行（分组表头） | N 格，每格写列定义里的 `label` |
| `data` | 数据行，**一表只有一行** | N 格，每格取对应字段，并按该数组循环 |
| `span` | 任意行 | **不拆格**，整格横向盖住整个列区，格内文字照常渲染 |

- 一表最多一个**列区**，位置由标记格所在的**网格列**决定；它两侧的格子就是固定列，不用配置。
- 标记格必须**整格只有标记**（`span` 角色例外，它就是和文字一起用的）。
- **展开出来的格子完全复制标记格**：字体、字号、边框、底纹、对齐都照搬，列源只给字段名、列标题和相对宽度。表头格样式由 `header` 格决定，数据格样式由 `data` 格决定。
- **角色必须写**，不写或写两个都会直接报错并提示三种写法；**数据行必须有且只能有一行**。
- `width` 是**相对权重**（缺省 1）：DOCX 总表宽不变、按权重分；XLSX 以起始列宽为基准乘出 N 列。
- 展开发生在循环展开之前，展开完就是「普通表格 + 普通占位符」，两行分组表头、横向合并、`merge=` 竖向合并照常可用。
- `${_index}` 是当前行号（1 起始），循环和列区里都能用。
- 一表两个列区、编码对不上、列源没配都会直接报错；列定义是空数组时删行 / 删格。**嵌套循环里的列区暂不支持**。

#### 🪆 递归渲染：循环行下面再挂一个列表

区域循环可以**嵌套**，层级不限：

```
{{#each orders}}            ← 外层区域开始（独占一行）
${order_no} | ${customer}
{{#each items}}             ← 内层区域开始（独占一行）
  ↳ ${sku} | ${qty}
{{/each}}                   ← 内层区域结束
{{/each}}                   ← 外层区域结束
```

内层数组有两种来源：

| 写法 | 数据形状 | 适用 |
| --- | --- | --- |
| `{{#each items}}` | 外层项自带 `items` 数组 | Provider / API 返回嵌套结构；SQL 用 `json_array(json_object(...))` 拼成 JSON 文本，渲染器自动解析 |
| `{{#each order_items where order_no = order_no}}` | 两个**扁平**数组 | SQL 最常用：`orders` + `order_items` 两个 `single:false` 块，内层按字段相等过滤 |

`where` 右边是当前作用域里的键（`order_no` / `item.order_no`），字面量要加引号（`'open'`）；比较时只去首尾空格、不忽略大小写（`'PAID'` 与 `'paid'` 是两个值），只支持单个等值条件，取不到值会直接报错。

标记必须**独占一行 / 一段**才是区域；`{{#each}}` 独占一行又没配对的 `{{/each}}` 时直接报错，不会退回成行内循环。

### 📝 DOCX 模板

支持的位置：**正文段落、表格（含嵌套表格）、页眉、页脚**。

```
报告编号：${report_no}          成品检验报告
检验员：${inspector:未填写}      日期：${date}
```

- 占位符可以和文字写在同一个段落里，不要求独占一行。
- Word 经常把一个占位符拆到多个 run（中途改过字体、从别处粘贴过），渲染器会先合并段落文本定位，再只改写占位符所在的那一小片，同一段里其他文字的格式原样保留。替换出来的值沿用占位符**起点**那个 run 的字体，所以一个占位符本身仍建议保持同一字体。
- 表格行循环：在要重复的那一行里，行首格写 `{{#each items}}`、行尾格写 `{{/each}}`，该行的边框、底色、字体随行复制。
- 段落块循环：`{{#each items}}` 和 `{{/each}}` 各自独占一段，中间可以有多段，整体按数组重复；段落块同样可以嵌套。
- 页眉页脚里的占位符、图片同样生效。
- 图片：占位符独占段落时（`${logo}` 单独一段）按图片字段的 `align` / `padding` 排版；和文字混排时（`签名：${sign} 完毕`）按行内图片插入，位置交给模板自身的排版。
- 不支持：条件判断、目录 / 域更新、公式。

### 📊 XLSX 模板

支持的位置：**任意工作表的单元格**。

| 单元格内容 | 生成结果 |
| --- | --- |
| `${qty}`（整格只有占位符） | 取到数字 → 写成数字单元格；取到布尔 → 写成布尔；其他 → 文本 |
| `数量：${qty} 件`（和文字混排） | 按文本替换，结果仍是字符串 |
| `{{#each items}}` … `{{/each}}`（行首格 + 行尾格） | 该行按数组重复，两个标记都会被清掉 |

- 只处理**文本单元格**：数字、布尔、公式单元格原样保留，不会被替换。
- 整格占位符取到数字时写成数字单元格，Excel 里能继续参与计算，导出 PDF 时也按数值排版；混排的则一律按文本。
- 行循环复制的是「单元格值 + 样式」，公式单元格会连公式一起复制；空数组时整行删除并上移。
- 图片必须**独占单元格**（`${logo}`）：图片锚定到该单元格，按 `align` 在格内水平对齐、四周留 `padding`；行高不够会自动撑高，列宽不够会自动加宽（只加不减）。
- 行循环里的合并区：行内的横向合并会随每份产出行重建；跨过循环块边界的竖向合并会随展开拉长（左侧分类列跨明细行的版式），块内其它跨行合并会被移除 —— 需要按数据分组竖向合并时改用 `merge=` 声明。
- 区域循环里的标记行会被整行删掉，所以 `{{#each}}` / `{{/each}}` 必须各自独占一行。
- 每个工作表都会渲染；完全空白的工作表在导出 PDF 时会被跳过，不会产生空白页。
- 不支持：公式重算（模板里的公式不重新计算）、条件判断。

### ⚖️ 两种模板对照

| 能力 | DOCX | XLSX |
| --- | --- | --- |
| 占位符位置 | 正文段落、表格单元格、页眉页脚 | 任意工作表的文本单元格 |
| 与文字混排 | 支持 | 支持（同一单元格内） |
| 明细行循环 | 表格行 / 表格区域 / 段落块 | 整行 / 行区域 |
| 循环闭合 | 行内标记隐式；区域与段落块需 `{{/each}}` | 行内标记隐式；区域需 `{{/each}}` |
| 递归渲染 | 区域嵌套，层级不限 | 区域嵌套，层级不限 |
| 动态列 | `header` / `data` / `span` 三种角色 | 同样三种角色，合并区随列区重映射 |
| 图片 | 段落内，可与文字混排 | 必须独占单元格 |
| 合并单元格 | 行复制保留原有结构；跨块竖向合并随展开拉长 | 单行横向合并随产出行重建；跨块竖向合并随展开拉长 |
| 数字 / 布尔 | 一律按文本渲染 | 整格占位符会写成数字 / 布尔单元格 |
| 页眉页脚 | 支持 | 无此概念 |

### 🕳 常见坑

1. **循环漏写 `each`**：`{{#user}}` 会被当成名为 `#user` 的占位符。渲染器直接拦截并提示正确写法。
2. **循环变量名对不上**：`{{#each report}}` 对应的是块编码 `report` 的数据块结果，不是数据库表名；块编码改了记得同步改模板。
3. **普通占位符取不到值不报错**：会输出空串。想暴露问题就给默认值，或用「模拟生成」看实际参数列表。
4. **Excel 标记写在非文本单元格**：数字格、公式格里写标记无效，先把单元格格式改成文本。
5. **图片字段的值不是图片**：空值按文本处理；URL 下载失败或格式不支持（svg / webp）会直接报错，错误信息里带字段名。
6. **不要指望条件判断**：目前没有 `{{#if}}`，需要按条件显示的内容，用数据块返回不同的数据，或拆成两份模板。

## 🪄 从填好的文档生成模板

手上已经有一份填好内容的报告，不想再从零手敲 `${...}`，可以让模块把它变成「模板 + 数据块」。四步：
**结构快照 → 标记计划 → 确定性落笔 → 渲染自检**。

- **快照**：读出段落、表格、每个单元格的坐标与文字，附上加粗 / 居中这类判断表头用的信号。坐标一律 0 起始，
  `cell` 是网格列号（横向合并的格子占多列、只记起始列）。
- **计划**：一份 JSON，说明哪个格子是变量、叫什么字段、属于哪个数据块。**模型只产出这份 JSON，碰不到文件**，
  落笔全部由代码按坐标执行，所以写错了能 diff、能重试、能人工改。
- **落笔**：写进去的就是下文「模板标记写法」里的语法，没有新方言——`${块.字段}`、`{{#each 块}}`、`{{#columns 块 data}}`。
- **自检**：用文档里的原值当模拟数据真渲染一遍，语法对但取不到数的问题（字段名拼错、数组不存在）只有这一步能发现。

### 标记计划能表达什么

| 写法 | 用途 |
| --- | --- |
| `value` | 一个格子或一段正文是变量，写成 `${块.字段}`；落在循环行里写短名 `${字段}` |
| `loop` | 明细行循环，一行按数组重复；多行样例只留第一行当模板行，其余整行删掉 |
| `region` | 区域循环，`at.row`~`at.rowTo` 整体重复，一个样品占好几行时用；样例行一行不删 |

`loop` / `region` 还可以带 `merge`（竖向合并列号）、`by`（合并分组键）。

标注只做单层循环：动态列（列数随数据变的交叉表）和嵌套循环（循环套循环、按字段关联过滤）不在范围内，
计划里出现这两类标记会被跳过，不影响其余标记落笔。它们仍可在模板里手写，只是不由这条链路生成。

### 数据块用什么数据

按字段生成常量查询：`select '2026-0011' as report_no`，不访问任何表、不需要建表、四种数据库都能直接跑
（Oracle 自动补 `from dual`）。换真实表时自行修改 SQL——生成的块就是普通 SQL 数据块，在管理页里改 SQL 即可。

### 让大模型出计划（默认关闭）

```yaml
doc-template:
  ai:
    enabled: true                 # 开启意味着文档正文会被发到 base-url 指向的服务
    base-url: https://api.deepseek.com
    api-key: ${AI_API_KEY}
    model: deepseek-chat
    max-attempts: 3               # 自检没过就把错误回灌给模型重来
```

只支持 OpenAI Chat Completions 兼容协议，换服务商只改地址和模型名（DeepSeek / 通义 / 文心 / Kimi / Azure 都能用）。
宿主自己注册一个 `DocTemplateAiClient` Bean 就完全接管模型调用，这些配置项都不参与。模型写错时会把
报错原文（带行号/段号）回灌重试，仍不行就把每次的原因列出来交给人工改。关掉时快照、自检、预览、落库都不受影响。

**不需要按模型调参**：输出上限一次给到 32K（它只决定模型能说多久，不按用量计费，想完会自己停），
服务商自己的上限更小时按它的报错自动降下来；推理模型的思考过程不管放在 `reasoning_content`、
`reasoning` 还是 `thinking` 里都能读到，思考里已经写出完整 JSON 时直接取用；服务商不认某个可选参数
（JSON 模式、温度）时会自动去掉它重试一次。默认走流式返回，思考过程与正文边生成边落进思维链；
服务端不支持流式时自动退回一次性返回（`doc-template.ai.stream: false` 可强制关闭）。确实需要厂商专有开关（关闭思考、调推理强度）时，
用 `doc-template.ai.extra-body` 原样透传，键名和取值以服务商文档为准。

管理页的「**AI 导入**」一步做完：上传文件、填名字与一句补充要求，提交后立刻在后台分析（不建模板），
列表与详情都自动刷新，能看到当前阶段与耗时，可以取消、失败后重新分析；
详情里能看每次尝试的思考过程、回答原文与失败原因，思考过程与正文边生成边刷新；顶部状态与阶段固定，滚到
思维链时也看得见当前在哪一步。分析成功后模板、版本与数据块在后台一次建好。
已经生成模板的任务可以「重新分析」，结果写回原模板（新增版本、重建数据块），上一轮的思维链记录一并清掉。
任务可以单条删除，也可以勾选后批量删除：执行中的不可删，删除只清任务本身（文件与思维链），
已经生成的模板保留。执行需要开启模型，未开启时无法创建导入任务，新建弹窗会给出配置说明。

文档很长、结构快照超过输入上限（`doc-template.ai.max-input-chars`）时，按段落、表格、工作表切成几片分别标注，
再合并成一份计划并整体自检：同一个数据块按编码合并、字段按名字合并，不会因为一次装不下就丢掉后半段内容。
字段的写法（日期格式、千分位、百分比、布尔文案、脱敏）也可以由模型在计划里直接声明，落笔时写进模板占位符，
例如 `${report_date|date(pattern=yyyy年M月d日)}`，格式跟着模板走。

## 🧩 示例模板

`docs/public/demo/` 下放了四套可以直接导入的示例模板，配套的数据块 SQL 一起给了。两份「综合示例」把各种写法集中在一份文档里（Word / Excel 各一份），另外两套是交付级的长报告，见 [示例模板](./docs/guide/examples.md)。

| 模板 | 模板编码 | 文件 | 格式 | 数据块 | 覆盖的写法 |
| --- | --- | --- | --- | --- | --- |
| 综合示例（Word） | `WordShowcase` | [`word-showcase.docx`](./docs/public/demo/word-showcase.docx) | DOCX / 导出 ORIGINAL | 6 个 SQL 块 + `demoProvider`(JAVA) + `demoApi`(API) + 3 本字典 | 占位符与默认值、手填参数、三种循环、嵌套与 `where`、竖向合并、循环行跨块合并、**动态列**、转换与字典、图片与二维码、三种数据源 |
| 综合示例（Excel） | `ExcelShowcase` | [`excel-showcase.xlsx`](./docs/public/demo/excel-showcase.xlsx) | XLSX / 导出 ORIGINAL | 6 个 SQL 块 + 3 本字典 | 整格数字与混排文本、行内与区域循环、嵌套、`merge` 两种列写法、循环行跨块合并、**动态列**、转换与字典、图片与二维码、多 sheet |
| 正式验收报告（Word） | `WordAcceptanceReport` | [`word-acceptance-report.docx`](./docs/public/demo/word-acceptance-report.docx) | DOCX / 导出 ORIGINAL | 20 个 SQL 块 | 交付级长文档、目录域、页眉页脚 |
| 正式验收报告（Excel） | `ExcelAcceptanceReport` | [`excel-acceptance-report.xlsx`](./docs/public/demo/excel-acceptance-report.xlsx) | XLSX / 导出 ORIGINAL | 5 个 SQL 块 | 多 sheet、合并单元格、KPI 卡片 |

数据块脚本：[`word-showcase.sql`](./docs/public/demo/word-showcase.sql)、[`excel-showcase.sql`](./docs/public/demo/excel-showcase.sql)、[`word-acceptance-report.sql`](./docs/public/demo/word-acceptance-report.sql)、[`excel-acceptance-report.sql`](./docs/public/demo/excel-acceptance-report.sql)。脚本按 `template_code` 关联模板，可重复执行。

### ⚡ 一键刷入（推荐）

不用手工建模板、传文件、跑 SQL：两个脚本会把 `docs/public/demo` 下的 4 套示例一次性刷进**正在运行的系统**，模板元数据、模板文件、数据块、数据字典全带上。

```bash
scripts\seed-demo.bat                 # Windows
scripts/seed-demo.sh                  # Linux / macOS
```

只需要 Node 18+（脚本只用内置 `fetch`，不用 `npm install`），不需要 MySQL 客户端——全程走 `/api/doc-template/**` 接口。先把服务跑起来（example 默认 `http://localhost:9150`），再执行脚本即可。

```bash
scripts/seed-demo.bat --dry-run       # 只解析并打印要写什么，不调接口
scripts/seed-demo.bat --only WordShowcase,ExcelShowcase
scripts/seed-demo.bat -b http://localhost:9000 --token <token>
```

| 参数 | 说明 |
| --- | --- |
| `-b, --base-url <url>` | 服务地址，默认 `http://localhost:9150` |
| `-t, --token <token>` | 直接用已有 token，跳过 `/demo/login` |
| `--username` / `--password` | 登录账号，默认 `admin` / `Admin@123`（example 的演示账号） |
| `--only <codes>` | 只刷指定模板，逗号分隔 |
| `-n, --dry-run` | 只解析不写入 |
| `--skip-file` / `--skip-blocks` / `--skip-dicts` | 跳过对应环节 |
| `--force` | 文件 sha256 相同也重新上传（会多一个版本） |

几个行为值得知道：

- 📌 **`*.sql` 是唯一数据源**：脚本直接解析 SQL 里的 `doc_template` / `doc_template_data_block` / `doc_template_dict` 三张表的 INSERT，改 SQL 脚本就跟着变，不用维护第二份清单。模板文件取同名的 `.docx` / `.xlsx`。
- 🔁 **可重复执行**：模板按 `template_code` 复用（已存在就不动元数据，与 SQL 的 `ON DUPLICATE KEY UPDATE` 语义一致），数据块按 `block_code` 增改，字典按 `dict_code` 增改且字典项「先清后插」，模板文件比对 sha256 后相同就跳过——重跑不会堆版本。
- 🚫 **SQL 数据源被禁用时会报错**：`doc-template.data-block.sql-enabled=false` 时新增 SQL 块会返回 400，脚本会把这条错误单独标出来，其他模板照常刷。

手工导入仍然可用，顺序：新增模板（编码 / 名称 / 文件类型 / 导出类型按下表填）→ 上传对应文件 → 执行 SQL → 「模拟生成」验证。

| 模板编码 | 模板名称 | 文件类型 | 导出类型 |
| --- | --- | --- | --- |
| `WordShowcase` | 综合示例（Word） | `DOCX` | `ORIGINAL` |
| `ExcelShowcase` | 综合示例（Excel） | `XLSX` | `ORIGINAL` |
| `WordAcceptanceReport` | 正式验收报告（Word） | `DOCX` | `ORIGINAL` |
| `ExcelAcceptanceReport` | 正式验收报告（Excel） | `XLSX` | `ORIGINAL` |

几点需要知道的：

- 🧪 **所有数据块都是 `select` 假数据**（`union all` 拼几行常量），不依赖任何业务表，执行完就能生成；换成自己的表时改 `sql` 即可。
- 🔗 **综合示例（Word）的 `demoProvider` / `demoApi` 依赖 example 模块**（`DemoOrderProvider` 与 `POST /demo/api/orders/{orderNo}`），只有 `doc-template-example` 启动着才有数据；换宿主时删掉或改成自己的 Provider / 接口即可。`demoApi` 回调 `127.0.0.1:9150`，接口挂在别的地址时改 `url`。
- ⌨️ **模拟生成要填 `inspector` / `orderNo` / `channel`**：`inspector` 是模板里手填的审核人（不填显示「未填写」），`orderNo` 给 `demoProvider`、`channel` 给 `demoApi`。补齐参数只列出参数映射里以 `$request.` 开头的键，写死的常量（如 `demoApi` 的 `orderNo`）不会列出来。
- 🌐 **图片与二维码会真的去取图**（5 秒超时、单张 5MB），离线环境请换成可访问的地址或先去掉 `imageFields` / `qrCodes`，否则整次生成 `FAILED`（二维码中间的小图取不到只打 warn，不影响出码）。

完整说明（模板结构、数据块逐项解释、常见坑）见 [`docs/guide/examples.md`](./docs/guide/examples.md)。

## 🗃 数据块数据源配置

数据块由「数据源配置」+「参数映射」两部分组成，三种类型共用这两个字段：

| 类型 | 配置里有哪些字段 | 参数映射作用 |
| --- | --- | --- |
| `JAVA` | `provider`，取宿主应用里 `DocumentDataProvider#getCode()` 的值 | 原样传给 `execute(params)` |
| `SQL` | `sql` / `single` / `maxRows` / `dataSource`（**不推荐**，见下文「SQL 数据源」） | 填充 SQL 里的 `:name` 占位 |
| `API` | `url` / `method` / `resultPath` / `timeoutMs` / `headers` / `query` / `body` | 替换 `{name}`、`${name}` 占位 |

> ⚠️ **取数方式的推荐顺序：`JAVA` > `API` > `SQL`。** `JAVA` 由宿主业务代码决定查什么，配置者只能在
> 下拉里选 Provider；`SQL` 等于把一条 SQL 的执行权交给配置者，风险最大，详见下文「SQL 数据源」。

### 🎛 在管理界面里配置

数据源配置和参数映射都是**按字段填表**，每个字段一个输入框；字段说明集中在弹窗右侧的「说明」侧栏里（默认收起），不占表单的位置：

- **每个字段一个输入框**，标签旁边带「填入示例」，点一下只填这一项，不影响其他已填内容。
- **说明侧栏**：弹窗标题栏右上角、关闭按钮左边的侧边栏图标控制展开 / 收起（默认收起），展开后按分组列出当前类型的字段名、JSON 键名和说明（能填什么、默认值、注意点），内容与表单同一份字段定义，改一处两边都变。
- **控件按字段类型自动切换**：文本 / 多行文本 / 数字（带单位）/ 布尔（二选一，用下拉）/ 下拉 / 键值对 / JSON（只有 API 的请求体是 JSON，因为接口本身就要 JSON）。
- **一行放三个**：表单是三列网格，窄字段（布尔、数字、下拉、单行文本）一行排三个，多行文本 / JSON / 键值对占满整行；`合并单元格对齐`（整篇文档一份设置）也排在这张网格里。
- **下拉项来自后端**：`Provider 编码` 列的是宿主应用注册的 Provider，`数据源` 列的是可用的 `DataSource` Bean，不用记名字。
- **切换数据源类型**时配置项整套换掉（重置为新类型的默认值），参数映射、图片字段、二维码字段与动态列保留。
- **字段名可以选**：图片字段、二维码字段、二维码中间小图、转换器这四处的字段名是「可输入下拉」，手填和选择都行。候选来自这个数据块最近一次取数的结果 —— 第一次点开字段名下拉会自动取一次（一个弹窗里只自动试一次），点「预览数据源」成功后也会填入，之后可用旁边的刷新按钮重取；打开弹窗、敲键盘都不发请求。取不到候选（结果为空、`$request.*` 参数没填、配置还没填完）就退回纯手输，不影响保存。
- **动态列**单独一个分组，里面是一个开关；关着时不往配置里写任何东西，打开后才出现「列源类型」和该类型的配置项。
- **排序不用填**：新建的数据块排在最后，执行顺序就是列表顺序。
- 表单里没有的扩展项不会被丢掉，保存时原样带回，界面上会提示「还有 N 个扩展项」。

字段定义集中在 `frontend/doc-template-ui/src/dataBlockFields.ts`，新增配置项只改这一个文件，界面自动跟着变。

### 🧮 SQL 数据源（不推荐）

> 🚫 **不建议使用，优先选 `JAVA` 数据源。**
>
> 配置一条 SQL 数据块，等于把「这个数据源账号能查到的所有表」交给模板配置者：只要能打开数据块编辑页
> （`auth.mode: none` 时就是任何能访问到端口的人），就能写一条 `select * from biz_order`，再生成一份
> 文档把结果导出去。模块能做的是**拦住误配置和低级绕过**，做不到真正的数据隔离。
>
> `JAVA` 数据源没有这个问题：查哪张表、带什么条件全在宿主业务代码里定，配置者只能从下拉里选一个 Provider。

确实需要时，配置长这样：

```json
{
  "sql": "select report_no, product_name, inspect_result from qc_report where report_no = :reportNo",
  "single": true,
  "maxRows": 1,
  "dataSource": "primary"
}
```

- `sql`：单条查询语句，用 `:name` 命名占位，**不要拼字符串**；参数值一律走 JDBC 占位符绑定，不会进入 SQL 文本。
- `single`（界面上是「返回数据格式」下拉，选项 单条 / 多条）：`true` 按单条返回（主信息）；`false` 按多条返回（结果是一个数组），配合模板里的 `{{#each 块编码}}…{{/each}}` 做明细行循环。
- `maxRows`：最多返回行数，默认取 `doc-template.data-block.default-max-rows`（500）。
- `dataSource`：可选，宿主应用里 `DataSource` 的 Bean 名称，默认用主数据源 `dataSource`。

#### 🛡 只读是怎么保证的

三层，由内到外：

| 层 | 做法 | 拦得住什么 |
| --- | --- | --- |
| 语句检查 | 剥离注释和字符串字面量后，首关键字必须是 `select` / `with`，代码区不得出现写操作、文件函数、锁行关键字，分号只允许出现在末尾 | `delete` / `update` / `drop`、`load_file`、`into outfile`、`for update`、`select 1; drop table t` 这类多语句 |
| 语法校验 | JSqlParser 解析，**只有解析结果是 `Select` 才放行** | `with x as (select 1) delete from t` 这类 CTE 写操作 |
| 只读连接 | 执行前 `Connection.setReadOnly(true)`，执行完恢复再归还连接池 | 前两层漏掉的写操作（MySQL / PostgreSQL 会置为只读事务） |

MySQL 的 `/*! ... */` 可执行注释按**代码**参与检查（服务器会执行里面的内容），`#` 行注释按注释处理。

以下写法都按合法查询放行：值里带分号（`where name = 'a;b'`）、语句前后带注释（`-- 说明` / `# 说明`）、结尾分号后跟注释（`select 1; -- 说明`）。

**这三层不是安全边界。** 解析器不认识的方言写法会直接报错（宁可拒也不放过），也有驱动只把 `setReadOnly` 当提示、并不真的生效。真正可靠的隔离是**给模块配只读数据库账号**——这是宿主侧唯一能兜住所有情况的措施。

#### 🙈 错误信息不回传数据库原文

SQL 执行失败时，接口和生成记录里只会看到：

```
SQL 执行失败（dataSource=primary），请检查 SQL 与数据源配置；详细原因见服务端日志
```

数据库原始报错（含表名、列名、SQL 片段）只写服务端日志，避免把盲注变成「显错注」。其他接口的兜底 500 同样只返回「服务内部错误，请查看服务端日志」，不回传异常内部信息。

#### 🔒 关掉 SQL 数据源

```yaml
doc-template:
  data-block:
    sql-enabled: false
```

关闭后保存 SQL 数据块直接报错、执行已有 SQL 数据块也报错，`JAVA` / `API` 数据块不受影响。

### 🌐 API 数据源

```json
{
  "url": "https://api.example.com/orders/{id}?name={name}",
  "method": "POST",
  "headers": { "Authorization": "Bearer ${token}", "Content-Type": "application/json" },
  "query": { "lang": "zh-CN" },
  "body": { "orderNo": "${id}", "channel": "${channel}" },
  "resultPath": "data",
  "timeoutMs": 5000
}
```

- **URL 传参**：`url` 里的占位符在路径和查询串里都能用，`{name}` 与 `${name}` 两种写法都认（如 `/orders/{id}?name={name}`）。值会做 URL 编码且只编一次，中文、空格、`&` 这类字符都能原样到达接口。
- **body 传参**：`body` 里的 `${name}` 同样会被替换；某个值整串就是一个 `${name}` 时按原始类型塞进去，对象、数组、数字、布尔都能带。
- `headers` / `query` 里的 `${name}` 也会替换；占位符没有对应参数会直接报错。
- `method` 只支持 `GET / POST`，默认 `GET`；`GET` 不发请求体，`POST` 才会带 `body`。
- `resultPath`：从响应 JSON 里取哪个节点作为数据块（如 `data`、`data.rows`、`data.rows.0.name`），留空表示用整个响应。
- `timeoutMs`：请求超时，默认取 `default-timeout-ms`（5000），上限由 `max-timeout-ms`（15000）兜住。
- 非 2xx 直接判定生成失败，错误信息里带状态码和响应体前 300 字符。

### 🔗 参数映射

管理界面里按「参数名 / 值」成对添加，效果就是一组键值对：

```json
{
  "reportNo": "$request.reportNo",
  "lang": "zh-CN"
}
```

- 值以 `$request.` 开头 → 取生成时传入的 `requestParams` 里的同名值（支持 `a.b` 嵌套）。
- 其他值按字面量常量处理；`1`、`true`、`{...}`、`[...]` 这类写法会按对应类型解析，不会被当成字符串。
- 数据源不需要入参时整个参数映射留空即可。

### 🖼 图片字段

数据块取到的值如果是一张图片，可以在数据块配置里声明它是图片字段，渲染时这个占位符会被替换成图片（而不是一串 URL/Base64 文本）：

```json
{
  "sql": "select report_no, logo, product_image from qc_report where report_no = :reportNo",
  "single": true,
  "imageFields": [
    "logo",
    { "field": "product_image", "width": 160, "height": 120, "align": "center", "padding": 4 }
  ]
}
```

- 写法：`["logo"]`、`"logo,photo"`、`{ "logo": 120 }`（只给宽度）、`{ "field": "logo", "width": 120, "height": 60 }` 都支持；键名也认 `image_fields` / `images`。
- **字段名只写字段名本身**（如 `logo`），不要带块编码或路径：写 `items.photo` 会被直接拒绝并提示改成 `photo`。模板那边可以带前缀，`${logo}`、`${report.logo}`、明细行里的 `${item.logo}` 都命中同一个声明。
- 取值支持三种：`http(s)://` 地址（服务端下载）、`data:image/png;base64,...`、裸 Base64（可带换行，也支持 `base64:` 前缀）；SQL 查出 BLOB 时直接返回 `byte[]` 也可以。
- 尺寸：宽高都写 → 等比缩放进这个框（不拉伸变形）；只写一边 → 按比例算另一边；都不写 → 用原图尺寸，超过 480px 宽等比缩小。
- 对齐：`align` 支持 `center`（默认）/ `left` / `right`，控制图片在单元格内的水平位置；管理界面「图片字段」里直接选。**图片独占段落/单元格时生效**，和文字混排的段落保持模板原有对齐。大小写和同义词都认（`Left` / `start` / `centre`），认不出来直接报错，不会静默按居中处理。
- 留白：`padding` 是图片四周的边距（像素），默认 4；Excel 里会自动把行高撑到「图片高 + 上下留白」，列宽不够时按「图片宽 + 左右留白」加宽（只加不减）。
- 位置：DOCX 里写在段落/表格单元格里即可，和文字混排也支持（`签名：${logo} 完毕`），单元格里只有图片时垂直方向也居中；XLSX 里需要占位符**独占单元格**（`${logo}`），图片锚定到该单元格并自动撑高行高。
- 明细行循环里的图片同样生效：模板行里写 `{{#each items}}${photo}{{/each}}`，数组每项的 `photo` 都按图片渲染。
- 值取不到（null / 空串）→ 按文本规则渲染（走默认值或空串），不会中断生成；值不是图片、下载失败、格式不支持 → 生成失败，错误信息里带字段名和原因，避免「图片位置一片空白」却查不出原因。
- 支持的格式：png / jpg 原样写入，gif / bmp / tif 等会先转成 png；svg、webp 不支持。

图片渲染默认就开启，**不需要任何配置**：远程图片 5 秒超时、单张上限 5MB、未声明尺寸时最大 480px 宽，超过即等比缩小。

### 🔳 二维码字段

数据块取到的是一个链接或编号、希望文档上直接出一张能扫的二维码时，在数据块配置里声明 `qrCodes`：

```json
{
  "sql": "select verify_url, trace_url, logo from qc_report where report_no = :reportNo",
  "single": true,
  "qrCodes": [
    { "field": "verify_url", "width": 140, "logoField": "logo" },
    { "field": "trace_url", "logoUrl": "https://minio.example.com/logo.png", "level": "H" }
  ]
}
```

- 模板里写 `${report.verify_url}`，取到的值按文本编码成二维码图片；明细行里写 `{{#each items}}${qr}{{/each}}` 就逐行出码。
- 字段名和图片字段一样**只写字段名本身**（如 `verify_url`），带块编码或路径会被直接拒绝。
- 尺寸、对齐、留白与图片字段同一套：宽高都不写默认 140px，只写一边按正方形算；`align` 支持 `center`（默认）/ `left` / `right`。
- 中间小图两种来源：`logoUrl` 填图片地址（`http(s)://`、`data:image/...;base64,...`、裸 Base64），或 `logoField` 指向**同一数据块**里的另一个字段（写字段名即可，不用带块编码）。两个都写时字段优先，取不到再回退地址。
- 带小图默认纠错级别 `H`（能纠正约 30% 的遮挡），不带小图默认 `M`；`level` 可显式写 `L` / `M` / `Q` / `H`（大小写都行），写别的直接报错。小图占二维码边长默认 22%（`logoRatio` 可调 0.1 ~ 0.35）。
- 同一个字段同时声明成图片和二维码时，按二维码渲染。
- 二维码内容为空 → 按文本规则渲染（走默认值或空串），不中断生成；中间小图取不到或格式不支持 → 二维码照常输出，只是不叠加小图。
- 管理页数据块配置里的「二维码字段」区块可以直接维护字段、尺寸、对齐和中间小图，不需要手写 JSON。

### 📐 动态列数据源

表格的列由数据决定时，在数据块配置里加一个 `columns` 对象，它本身就是一个数据源（三种取数方式都能用）：

```json
{
  "sql": "select item_name, item_value from inspection_item where report_no = :reportNo",
  "single": false,
  "columns": {
    "type": "SQL",
    "sql": "select field, label, width from item_column order by seq"
  }
}
```

- `type` 取 `JAVA` / `API` / `SQL`，**不写就沿用数据块自己的类型**；其余键与主数据源同名同义。
- **参数映射共用块级那一份**（`param_config`），不用给列源再配一遍；`single` 对列源没有意义，配了也忽略。
- 列源返回数组，每项描述一列：

| 元素键 | 必填 | 说明 |
| --- | --- | --- |
| `field` | ✅ | 取值字段名，只认 `[A-Za-z0-9_.]+`（点号可写嵌套路径） |
| `label` | | 列标题，留空用 `field`；**不走转换器** |
| `width` | | **相对权重**，缺省 1 |

- 元素也可以直接写字符串：`["jan","feb"]` 等价于两个只有 `field` 的列。
- **样式不在这里配**：字体、边框、底纹、对齐全部沿用模板里写标记的那一格（表头格管表头、数据格管数据），列源只管「叫什么、取哪个字段、多宽」。
- 字段名重复（忽略大小写）报错；超过 `maxColumns`（默认 200）报错，这是防呆的性能护栏。
- 不配 `columns` 时行为完全不变，只有模板里写了 `{{#columns}}` 才会提示「没有配置列源」。
- 管理页的「动态列」分组里打开开关就能配，不用手写 JSON。

### 🔄 字段值转换与数据字典

数据库里存的是 `0/1`、时间戳、`PAID`，文档上要显示「是」「2026-10-30」「已支付」——无需修改 SQL，声明即可：

```json
{
  "provider": "demoReport",
  "converters": [
    { "field": "status", "type": "dict", "args": { "code": "order_status" } },
    { "field": "amount, total", "type": "number", "args": { "scale": 2, "grouping": true } },
    { "field": "created_at", "type": "date", "args": { "pattern": "yyyy-MM-dd" } }
  ]
}
```

- 两个位置：数据块配置 `converters`（管整个块，含嵌套对象与明细行），模板占位符 `${amount|number:2}`（管单个位置，**优先级更高**）。
- 内置 `date` / `number` / `boolean` / `percent` / `upper` / `lower` / `trim` / `mask` / `dict`；宿主实现 `DocTemplateValueConverter` 注册成 Bean 即可扩展，同名覆盖内置。**数据块里的转换是整列批量执行的**（`convertBatch`，明细几百行也只调一次），需要查库/调接口的宿主转换器覆盖它就不会 N+1。
- 转换链写在默认值之后：`${amount:0|number:2}` → `0.00`；可串联 `${name|trim|upper}`。
- **认不出来的值原样输出**（不会中断生成）；参数写错（日期格式非法、`dict` 少了 `code`）会直接报错并带上转换器名。`mask` 的 `mode`、`number` 的 `rounding` 例外：写错按默认值处理，只在日志里告警一次。
- 数据字典是全局资源，**主子表结构**：`doc_template_dict`（主表，`dict_code` + `dict_name`）配字段编码，`doc_template_dict_item`（子表，`item_value` → `item_label`）配值到显示名的映射；管理页「数据字典」左侧选字典、右侧维护映射（按页加载）。`dict` 转换器按 `dict_code` 换显示名，查不到时由 `args.fallback` 决定原样输出 / 空串 / 字面量。
- **同一次生成里每本字典只查一次库**（明细几百行也只发一条 `SELECT`），生成结束即清理缓存，改完字典立即生效。

### ⚙️ 执行规则

- 生成时按 `sort_order`、`id` 依次执行状态为 `ENABLED` 的数据块（管理界面不提供排序输入，执行顺序即列表顺序），结果以**块编码**为命名空间放进渲染参数：块编码 `report` + `single: true` 时，模板里写 `${report.report_no}`。
- 任一数据块执行失败，整次生成记为 `FAILED`，错误信息形如「数据块「检验报告主信息」执行失败：…」，可在「生成记录」里直接看到。
- 请求里手填的参数优先级高于数据块结果；但**空串不覆盖**数据块取到的值——模拟生成弹窗不会给数据块管理的占位符补空串，避免把取数结果冲掉。
- 安全边界：SQL 数据块要过语句白名单 + 只读连接，但**仍不推荐使用**（详见上面「SQL 数据源」一节），可用 `sql-enabled: false` 整体关掉；API 只允许 `http`/`https`，可用 `doc-template.data-block.allowed-hosts` 限制主机。

```yaml
doc-template:
  data-block:
    enabled: true            # 关闭后生成时只用请求里手填的参数
    sql-enabled: true        # 对外系统建议 false，改用 JAVA 数据源
    default-max-rows: 500
    default-timeout-ms: 5000
    max-timeout-ms: 15000
    allowed-hosts: []        # 留空不限制，支持 *.example.com
```

管理界面里新增/编辑数据块时，切换「数据源类型」会自动带出该类型的默认配置；每一项都能单独点「填入示例」，已填的其他项不会被覆盖。

## 🚧 当前边界

**已实现**：模板元数据 CRUD、文件上传/版本/下载/预览、删除时同步清理云存储、数据块 CRUD（**表单化配置**）与**执行器（Java Provider / SQL / API 三种数据源）**、DOCX/XLSX 占位符渲染（含明细行循环、**动态列**、**图片字段与二维码字段**）、**字段值转换与数据字典**、模拟生成、内置 PDF 导出、生成记录与结果文件、Provider 列表、可插拔认证（none / custom）、嵌入式管理页面（模板信息与数据块合并为双 Tab 弹窗）、示例 iframe/代理/认证配置。

**尚未实现**：复杂模板语法（条件判断、图表）、循环块内部的跨行合并（改用 `merge=` 声明）、异步生成任务队列、细粒度业务数据权限适配器。

## 🔐 直接访问页面与认证

后端启动后访问 `http://localhost:9150/doc-template/`。页面路由：`/doc-template/templates`（模板管理，数据块在模板编辑弹窗的第二个 Tab 中维护）、`/doc-template/generate-records`（生成记录）。如果端口不是 9150，请替换为实际端口。

### 🧩 认证方式

模块只识别「当前调用方是谁」（用于生成记录的操作人），**不做权限码校验，也不创建用户/角色/登录表**。

Starter **不内置任何认证框架的适配器**，pom 里也不带任何认证框架依赖，只提供一个 SPI 接口 `DocTemplateAuthorizer`。宿主用自己已有的方式识别身份实现它即可——会话、Token、网关透传、自建上下文都是一样的写法。

`doc-template.auth.mode` 只有两个取值：

| mode | 行为 | 宿主需要做 | 未登录时 |
| --- | --- | --- | --- |
| `none` | 不校验登录态，操作人取 `anonymous-user`；配了 `user-header` 则从该请求头取 | 什么都不用做 | 不拦截 |
| `custom` | 使用宿主注册的 `DocTemplateAuthorizer` Bean | 写一个 Bean（几行代码） | 实现返回 `null` → 401 |

```yaml
doc-template:
  auth:
    mode: none            # none | custom
    anonymous-user: anonymous
    # user-header: X-User-Id   # 仅 none 模式：从网关透传的可信请求头取操作人
```

启动时会打印生效模式与身份来源；`none` 模式额外打一条 WARN，提醒接口对外开放。

### 🔌 接入宿主已有的身份来源

只有一个方法要写：返回当前调用方标识，取不到返回 `null`。身份从哪来由宿主决定，Starter 不关心。

**从宿主自己的请求上下文取**（最常见，登录态由宿主的过滤器/拦截器写入）：

```java
@Bean
DocTemplateAuthorizer docTemplateAuthorizer() {
    return () -> CurrentUserHolder.getUserId();   // 取不到就返回 null
}
```

**从网关透传的请求头取**（网关已鉴权，模块只读头）：

```java
@Bean
DocTemplateAuthorizer docTemplateAuthorizer() {
    return () -> {
        HttpServletRequest request =
                ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        String userId = request.getHeader("X-User-Id");
        return (userId == null || userId.isBlank()) ? null : userId;
    };
}
```

**从请求自带的 Token 解析**（无框架依赖，自己解析即可）：

```java
@Bean
DocTemplateAuthorizer docTemplateAuthorizer() {
    return () -> {
        HttpServletRequest request =
                ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        return tokenService.resolveUserId(request.getHeader("Authorization"));   // 失败返回 null
    };
}
```

然后打开开关：

```yaml
doc-template:
  auth:
    mode: custom
```

写实现时注意三点：

- ⚠️ **不要抛异常**，未登录就返回 `null`。抛出去会被兜底成 500，而不是 401。
- ⚡ **实现要轻**：每个 `/api/doc-template/**` 请求都会调一次，不要在里查库。
- 🧵 **必须在请求线程内取得到身份**。宿主如果用异步线程池处理请求，要自己在实现里把上下文带过去（`RequestContextHolder` 或自建 `ThreadLocal` 透传）。

### 🚪 `none` 模式：网关已经鉴权的情况

如果网关层做了统一鉴权、模块只想在生成记录里留下真实操作人，不用写 Bean，配一个透传请求头即可（模块只读这个头，不校验）：

```yaml
doc-template:
  auth:
    mode: none
    user-header: X-User-Id   # 值由网关写入，模块直接拿来当操作人
```

> 🚨 风险提示：这个模式下 `/api/doc-template/**` 对所有能访问到端口的调用方开放，生产环境不要用。

### 🧪 示例：`doc-template-example` 的登录模块与模式切换

> 该模块是作者自用的示例宿主，**不在发布包范围内**，只用来把两种模式都跑通。下面的账号、登录页、Cookie 配置都只服务于演示，生产宿主应当接自己的身份来源。

example 模块内置了一个极简登录（内存用户），切换模式不用改代码、不用重新打包。

**账号**（重启即失效）：`admin / Admin@123`、`demo / Demo@123`

**切换方式**——加启动参数即可：

```bash
# 无认证（默认档）：直接进 /doc-template/
java -jar doc-template-example.jar

# 默认档上单独打开认证：未登录访问 /doc-template/ 会跳到登录页，登录后自动跳回
java -jar doc-template-example.jar --doc-template.auth.mode=custom

# 连真实 MySQL + MinIO：dev / local 两个 profile 里已经配好 auth.mode=custom
java -jar doc-template-example.jar --spring.profiles.active=dev    # 地址全走环境变量
java -jar doc-template-example.jar --spring.profiles.active=local  # 地址写在个人文件里
```

IDEA 里把同样的参数写进 Program arguments 即可。

**example 里的三个文件**：

| 文件 | 作用 |
| --- | --- |
| `DemoLoginController` | `/demo/login`、`/demo/logout`、`/demo/me`，签发一个极简会话 token |
| `DemoDocTemplateAuthorizer` | 唯一需要宿主写的东西：把示例会话里的用户标识桥接成 `DocTemplateAuthorizer` |
| `static/demo/login.html` | 登录页，登录成功后把 token 写进 `localStorage.token` |

未登录打开管理页时跳登录页，靠的是配置 `doc-template.auth.login-page: /demo/login.html`（Starter 自己 302，宿主不用写拦截器）；换成宿主的登录页就改这一项，见 [认证接入](./docs/guide/auth.md)。

**为什么不用改前端**：内嵌管理页默认就从 `localStorage.token` 读 token，并按 `Authorization: Bearer <token>` 发送；登录页和管理页同源，`localStorage` 共享，登录后即可直接使用。示例的会话同时写 Cookie，是为了让页面导航和 iframe 预览这类**无法自定义 header** 的请求也能带上会话。

> 🍪 **登录接口不在根路径时，必须显式配 Cookie 的 `path: /`。** 不配的话浏览器会把 Cookie 默认限定在登录接口所在目录（例如 `/demo`），`/doc-template/` 和 `/api/doc-template/**` 全都收不到会话——症状是「登录成功但页面又被弹回登录页」。这是通用结论，与具体认证方案无关。

> 🔁 注意：`mode` 是启动期配置，切模式需要重启。这是有意的——认证开关不应该在运行时被动态改掉。

### 📌 注意事项

- 模块**只做认证（当前调用方身份），不做授权（可执行的操作）**，所以不需要给宿主菜单/角色配任何权限码，也不需要任何菜单表记录。
- 模块的拦截器只作用于 `/api/doc-template/**`，静态页面 `/doc-template/**` 永远放行——页面本身不含数据，数据都在接口后面。宿主自己的全局拦截器仍需放行这两个前缀。
- 配置了 `mode: custom` 但容器里没有 `DocTemplateAuthorizer` Bean 时**启动直接失败**，不会悄悄退化成无认证：

  | 配置 | 缺少 | 启动行为 |
  | --- | --- | --- |
  | `mode: custom` | `DocTemplateAuthorizer` Bean | 抛 `IllegalStateException`，提示实现接口 |
  | `mode: none` | — | 正常启动 + WARN 日志 |

- 非 `none` 模式下未认证返回 `401 {"code":401,"msg":"..."}`；前端可用 `DOC_TEMPLATE_CONFIG.loginUrl` 指定登录页，401 时自动跳转并带 `redirect` 参数。
- 前端 token 传递要和宿主对齐：内嵌前端默认从 `localStorage.token` 读值，按 `Authorization: Bearer <token>` 发送。宿主用别的存储键/请求头/前缀时，通过 iframe 查询参数传进去（不要把 token 本身放 URL）：

  ```html
  <iframe src="/doc-template/?tokenStorageKey=Admin-Token&tokenHeader=Authorization&tokenPrefix=Bearer&layout=bare"></iframe>
  ```

- 🖼 **嵌进内容区时加 `layout=bare`**：页面默认带左侧栏（品牌 + 菜单 + 页脚）和顶栏标题，直接嵌进宿主的内容区会和宿主的菜单叠成两条导航。`layout=bare` 把左侧栏和顶栏都去掉，页面上只剩内容区，切页面靠宿主的菜单改 iframe 地址（`/doc-template/templates?layout=bare`、`/doc-template/generate-records?layout=bare`）；不加这个参数（或直接访问 `/doc-template/`）仍是完整布局。

- 🔑 **预览/下载要留意请求方式**：`/templates/versions/{id}/preview`、`/generate-records/{id}/preview` 这类地址会被浏览器/iframe 直接打开，**不会携带 `Authorization` 头**。宿主只认 header 时这些地址会 401；解决办法是让会话同时写 Cookie，或把前端改成 `fetch` + Blob 拉取后再预览。

## 💾 数据源与存储接入

### 🧭 设计原则：Starter 不自带数据库连接，也不预设存储

`doc-template-spring-boot-starter` 的 `resources` 目录里**没有任何 `application.yml`**，启动时也不会创建连接池。它只做两件事：

1. 从宿主容器里拿一个现成的 `DataSource`，用它建 Mapper、建元数据表、跑 SQL 数据块；
2. 文件存储也不预设外部服务——宿主不配 `doc-template.storage` 时落本地磁盘，配了 `s3` 才连对象存储。

所以打包发布出去的 jar 天然是「零外部依赖配置」的，宿主配什么它就用什么。

### 🛣 三种接法

| 场景 | 配置 | 说明 |
| --- | --- | --- |
| 单库（推荐） | 只配宿主的 `spring.datasource`，**不配** `doc-template.datasource` | 元数据表和业务表同库，SQL 数据块 `dataSource` 留空即可 |
| 独立模板库 | 额外配 `doc-template.datasource.url` | Starter 另建一个 Hikari 池（`doc-template-pool`），元数据表落在该库；业务表仍在宿主库，SQL 数据块用 `dataSource: docTemplate` 指过去 |
| 宿主多数据源 | 不配 `doc-template.datasource` | 按 `dataSource` → `dynamicDataSource` → `masterDataSource` → `primaryDataSource` → `@Primary` 的顺序自动挑一个；也可在数据块里直接写 Bean 名 |

```yaml
# 场景一：单库（最常见的用法）
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/doc_template?useUnicode=true&characterEncoding=utf8&serverTimezone=GMT%2B8
    username: root
    password: ${DB_PASSWORD}

doc-template:
  enabled: true
  auth:
    mode: none
  # datasource 整段不配 = 复用上面的宿主数据源
```

```yaml
# 场景二：模板元数据单独一个库
doc-template:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/doc_template?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    driver-class-name: com.mysql.cj.jdbc.Driver # 可省略，按 URL 自动推断
    username: doc_template
    password: ${DOC_TEMPLATE_DB_PASSWORD}
    maximum-pool-size: 5
    connection-timeout: 30000
```

启动后会打印一块配置摘要，「数据源」一行就是实际选中的库：

```
  数据源     宿主数据源(dataSource) · MySQL 8.0.36
```

### 📦 存储接入

存储和数据库一样，**模块不预设任何外部服务**：

| 配置 | 实际存储 | 依赖 |
| --- | --- | --- |
| 完全不配 `doc-template.storage` | 本地磁盘 `doc-template.base-path`（默认 `./data/doc-template`） | 无，开箱即跑 |
| `type: local` | 同上，可自定义 `base-path` | 无 |
| `type: s3` | S3 兼容存储（MinIO / RustFS / 阿里云 OSS 的 S3 接口） | 需要 endpoint、bucket、密钥 |

也就是说，宿主未配置 storage 时模块仍可正常使用，文件落在本地目录；要接对象存储，由**宿主自己**配这一小段：

```yaml
doc-template:
  storage:
    type: s3
    endpoint: http://127.0.0.1:9000 # MinIO/RustFS API endpoint，不是控制台端口
    region: us-east-1
    bucket: doc-template
    access-key: ${DOC_TEMPLATE_S3_ACCESS_KEY}
    secret-key: ${DOC_TEMPLATE_S3_SECRET_KEY}
    path-style-access: true
    prefix: doc-template
```

启动摘要里「文件存储」一行就是当前实际使用的存储：

```
  文件存储   本地磁盘 /app/data/doc-template（默认）
  文件存储   S3 兼容存储 http://127.0.0.1:9000 · bucket=doc-template · prefix=doc-template
```

使用前请：

1. 数据库 schema 可用；启动时会自动检测并创建缺失的文档模板表（`doc-template.initialize-schema` 默认 `true`）。
2. 用 S3 时需提前创建 bucket（例如 `doc-template`）并给 access key 读写权限，当前 Starter 不会自动建 bucket。
3. 模板文件在 S3 模式下保存为对象 key，下载接口从 S3 拉取后回传，不要求浏览器直连 bucket。

注意：存储配置完全独立于宿主已有的 OSS/MinIO 配置，不会自动复用宿主的对象存储客户端。

文件位置是**按记录落库的标识**：本地存储写相对路径，S3 写 `s3://bucket/key`。改 `doc-template.storage.type` 只影响之后的上传，不会搬迁已有文件：

| 记录里的位置 | 当前配置 | 读取结果 |
| --- | --- | --- |
| `s3://...` | `type: local`（或不配） | 400，提示该文件在 S3 上、当前实例未启用 S3 存储 |
| 相对路径 | `type: s3` | 仍按本地磁盘读，找不到时提示文件不存在 |
| `s3://...` | `type: s3` | 正常读取 |

三种情况都不返回 500。删除不受影响：对象不可达时只记 warn 日志并跳过对象删除，数据库记录照常删除。

### 🖥 本地调试：example 就是「示例宿主」

`backend/doc-template-example` 本身就是一个完整的宿主项目：它用 `spring.datasource` 提供数据源、用 `doc-template.storage` 提供存储，Starter 只是被它依赖引入。所以本地调试不需要给 Starter 单独配库或配存储，只改 example 的配置即可。

example **不自带内存库**，必须带 `dev` 或 `local` 启动（不带 profile 会因为缺少 `DataSource` 启动失败）：

| 启动方式 | 数据源 | 文件存储 | 认证 | 用途 |
| --- | --- | --- | --- | --- |
| `--spring.profiles.active=dev` | 环境变量 `DOC_DB_*` 指向的库（MySQL / MariaDB、PostgreSQL、SQL Server、Oracle 都能连） | 环境变量 `DOC_S3_*` 指向的对象存储 | `custom` | 团队/CI 共用，地址与凭据全部走参数 |
| `--spring.profiles.active=local` | `application-local.yml` 里的真实库 | 同文件的 MinIO | `custom` | 作者本地，地址写死在个人文件里（不进 git） |

两个档位都不需要改 Starter 的代码或配置——差异全部落在 example（宿主）这一侧；想关掉认证加 `--doc-template.auth.mode=none` 即可。

```bash
# 连真实库本地调试（团队共用档，先设好环境变量）
mvn -pl doc-template-example -am spring-boot:run -Dspring-boot.run.profiles=dev
# 或者
java -jar doc-template-example/target/doc-template-example-0.3.1.jar --spring.profiles.active=dev
# 自己的机器：地址写在 application-local.yml 里，直接跑
java -jar doc-template-example/target/doc-template-example-0.3.1.jar --spring.profiles.active=local
```

`dev` 档的连接串与凭据全部来自环境变量，缺任何一项都会启动失败并提示 `Could not resolve placeholder`：

```bash
export DOC_DB_URL='jdbc:mysql://127.0.0.1:3306/doc_template?...'
export DOC_DB_USERNAME=root
export DOC_DB_PASSWORD=your_password
export DOC_S3_ENDPOINT='http://127.0.0.1:9000'
export DOC_S3_ACCESS_KEY=your_access_key
export DOC_S3_SECRET_KEY=your_secret_key
# 可选：DOC_S3_REGION（默认 us-east-1）、DOC_S3_BUCKET（默认 doc-template）
# 可选（管理页「AI 导入」用，两个都要给）：只给 key 不给 enabled 不生效
export DOC_AI_ENABLED=true
export DOC_AI_API_KEY=your_api_key
# 可选：DOC_AI_BASE_URL（默认 https://api.deepseek.com）、DOC_AI_MODEL（默认 deepseek-chat）
```

`application-dev.yml` 进 git（不含任何真实地址和凭据），`application-local.yml` 已被 `.gitignore` 忽略、只留在本机。两个文件都只属于 example 模块（示例宿主），不会进入 Starter 的 jar；Starter 发布给宿主使用时，宿主的 `spring.datasource` 是什么就连什么。

### 🔌 数据库驱动

**Starter 不内置任何数据库驱动**——驱动由宿主在自己的依赖里声明：

```xml
<!-- MySQL / MariaDB -->
<dependency>
  <groupId>com.mysql</groupId>
  <artifactId>mysql-connector-j</artifactId>
  <scope>runtime</scope>
</dependency>

<!-- PostgreSQL -->
<dependency>
  <groupId>org.postgresql</groupId>
  <artifactId>postgresql</artifactId>
  <scope>runtime</scope>
</dependency>

<!-- SQL Server -->
<dependency>
  <groupId>com.microsoft.sqlserver</groupId>
  <artifactId>mssql-jdbc</artifactId>
  <scope>runtime</scope>
</dependency>

<!-- Oracle -->
<dependency>
  <groupId>com.oracle.database.jdbc</groupId>
  <artifactId>ojdbc11</artifactId>
  <version>23.26.2.0.0</version>
  <scope>runtime</scope>
</dependency>
```

版本交给 Spring Boot BOM 管，不用写（Oracle 驱动不在 BOM 里，要自己写版本）。宿主的 `spring.datasource` 里 `driver-class-name` 也可以不写，按 JDBC URL 自动识别；只有模块单独连另一个库（配了 `doc-template.datasource.url`）时才需要在该段里显式写驱动类名。自动建表目前支持 MySQL、MariaDB、PostgreSQL、SQL Server 2016+ 和 Oracle 12c+。

## 📤 对外坐标

发布到 Maven Central，命名空间 `io.github.violateer`（GitHub 账号验证）：

| 坐标 | 说明 |
| --- | --- |
| `io.github.violateer:doc-template-spring-boot-starter` | 宿主直接引入这一个 |
| `io.github.violateer:doc-template-core` | 只实现 `DocumentDataProvider` 的业务模块可单独依赖，零传递依赖 |

`doc-template-parent` 也会一并发布（子模块靠它解析父 POM），不需要宿主直接引用。示例宿主 `doc-template-example` **不在发布范围**。

## 📜 开源协议

[Apache License 2.0](./LICENSE)。
