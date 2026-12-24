# API Contract

本文件记录现有接口以及个人求职 Agent 的目标接口。标记为“计划中”的接口、字段和状态属于设计方案，将在对应功能的 TDD 开发中细化。已实现接口的行为见后续章节。

## Core API

| 接口 | 职责 | 状态 |
|---|---|---|
| `GET /api/health` | 健康检查 | 已实现 |
| `POST /api/documents` | 创建候选人文档 | 已实现 |
| `GET /api/documents/{id}` | 按 ID 读取文档，不存在返回 `404` | 已实现 |
| `POST /api/documents/{id}/facts/extract` | 同步提取、校验并保存候选事实 | 已实现（mock） |
| `GET /api/documents/{id}/facts` | 查询已保存的候选事实 | 已实现 |
| `PATCH /api/facts/{id}/review` | 确认、修改或拒绝事实 | 已实现（首次审核） |
| `POST /api/jobs` | 创建单条岗位描述，供用户录入及后续系统导入 | 已实现 |
| `GET /api/jobs/{id}` | 读取岗位描述 | 已实现 |
| `POST /api/career-recommendations` | 根据简历和可选偏好生成职业方向推荐草稿 | 计划中 |
| `GET /api/career-recommendations/{id}` | 查询职业方向及其分析依据 | 计划中 |
| `POST /api/jobs/discover` | 基于职业方向及筛选条件检索、保存候选岗位 | 计划中 |
| `POST /api/analyses` | 发起具体岗位的匹配分析 | 计划中 |
| `GET /api/analyses/{id}` | 读取具体岗位分析结果 | 计划中 |
| `POST /api/job-comparisons` | 比较多个真实或测试岗位，按投递上限返回排序草稿 | 计划中 |
| `GET /api/job-comparisons/{id}` | 读取多岗位分析、证据和排序 | 计划中 |
| `PATCH /api/analysis-versions/{id}/review` | 审核某个分析版本或其中的推荐结论 | 计划中 |
| `POST /api/analysis-versions/{id}/feedback` | 保存针对分析结论或证据引用的人工反馈 | 计划中 |
| `POST /api/analysis-versions/{id}/reanalyse` | 根据当前有效事实及反馈生成新版本 | 计划中 |
| `GET /api/analysis-versions/{id}` | 查询特定分析版本及其审核、反馈和来源 | 计划中 |
| `POST /api/preparations` | 为已确认的目标岗位生成简历优化及带引用的面试准备建议 | 计划中 |
| `GET /actuator/health` | Spring Boot Actuator 健康状态 | 计划中 |
| `GET /actuator/prometheus` | Prometheus 指标端点 | 计划中 |

## AI Service

| 接口 | 职责 | 状态 |
|---|---|---|
| `GET /health` | 健康检查 | 已实现 |
| `POST /v1/facts/extract` | 从文本中提取带来源的候选事实 | 已实现首行 mock，整份文本的真实 LLM 提取计划中 |
| `POST /v1/careers/recommend` | 结合简历、有效事实及偏好形成职业方向草稿，可接收反馈 | 计划中 |
| `POST /v1/jobs/discover` | 通过岗位库或招聘信息源检索候选岗位及来源 | 计划中 |
| `POST /v1/jobs/requirements/extract` | 将岗位文本解析为硬性要求、核心要求和优先条件 | 计划中 |
| `POST /v1/matches/analyse` | 结合有效事实、岗位要求及反馈形成匹配分析或重新分析草稿 | 计划中 |
| `POST /v1/preparations/generate` | 根据已确认事实和岗位要求检索相关资料，生成准备建议 | 计划中 |
| `POST /v1/evaluations/run` | 运行离线评测 | 计划中 |

## 职业方向推荐（计划中）

### POST /api/career-recommendations

输入已保存的 `documentId`，允许附带求职偏好。调用时无需预先创建岗位或提供岗位 ID。Core API 读取简历和已保存的候选事实，如果尚未提取事实，可以先执行事实提取，再调用 AI Service。返回包含分析版本的职业方向推荐草稿。

预期请求示例：

```json
{
  "documentId": "f89bdc46-ff21-4e8c-8319-af1dd70ac001",
  "preferences": {
    "locations": ["上海"],
    "employmentTypes": ["full-time"]
  }
}
```

推荐结果至少包含以下信息。

| 字段 | 含义 |
|---|---|
| `id` / `analysisVersionId` | 职业推荐记录 ID 及当前分析版本 ID |
| `documentId` | 来源文档 ID |
| `status` | 分析审核状态，初始为 `PENDING_REVIEW` |
| `candidateProfile` | 经历与能力的综合分析，关联支持事实 |
| `recommendations` | 各职业方向、对应结论 ID、推荐理由、证据引用、能力缺口及不确定性 |
| `preferences` | 用户提供的实际分析条件 |

每项证据引用包含 `factId` 及其在该分析版本中的审核状态。Core API 校验事实归属、证据引用、审核状态及版本一致性。草稿可以引用 `PENDING_REVIEW` 或 `CONFIRMED` 事实，`REJECTED` 事实不得作为有效依据。事实支持不足时应输出信息不足，可返回空推荐列表及原因。

### POST /v1/careers/recommend

Core API 向 AI Service 提供原始文档内容、适用的有效事实快照（ID、类型、内容、证据及审核状态）、必要的排除信息、求职偏好和重新分析所需反馈。AI Service 返回结构化综合分析、职业方向、事实引用、理由、缺口和不确定性，由 Core API 初始化分析状态及版本。AI 结果不得自行确认事实或批准分析。

## 岗位检索（计划中）

`POST /api/jobs/discover` 接收职业方向推荐或搜索方向及可选的地点、公司等筛选条件。Core API 调用 `POST /v1/jobs/discover`，校验返回数据并保存为可查询的 `JobDescription`。用户也可以通过已实现的 `POST /api/jobs` 补充岗位。

系统检索的岗位需要具有岗位名称、公司、JD 原文、来源标识、来源链接（适用时）、采集时间和岗位状态（在招、已关闭或未知）。预置测试岗位明确标注测试来源。系统应依据来源标识去重并支持重复检索，保留匹配分析引用的岗位版本或内容快照。找不到可核验岗位时返回空候选列表及可理解的原因，仍可查看职业方向推荐。数据源或网络调用失败应返回明确的失败结果，供用户重试。

## 匹配分析与多岗位推荐（计划中）

`POST /api/analyses` 接收文档 ID 和具体岗位 ID 生成匹配草稿，`POST /api/job-comparisons` 接收文档 ID、候选岗位 ID 列表及可选投递上限。候选岗位可由系统检索或用户导入。同一组候选使用一致的匹配规则；每个结论需要关联候选事实及岗位要求，并输出岗位排序理由。

### 匹配结果最低字段

- `analysis_version_id`、`status`：分析版本及其审核状态。
- `eligibility`：`eligible`、`ineligible` 或 `unknown`，以及逐项原因。
- `matched_requirements`：岗位要求、对应的 `fact_id`、证据引用和依据的审核状态，正式的已匹配判断仅依赖已确认事实。
- `missing_requirements`：暂无事实支持的要求，不得写成用户不会。
- `transferable_strengths`：可迁移但并非直接满足的经历。
- `risk_flags`：筛选或面试风险。
- `score_breakdown`：各维度分数和权重。
- `recommendation_level`：`recommended`、`stretch` 或 `not_recommended`。
- `next_actions`：投递前可真实完成的补强任务。

岗位硬性条件已知不满足或岗位已关闭时不得进入推荐投递名单，资格为 `unknown` 或招聘状态无法核实时提示需要核实的信息。比较结果包含前 N 个推荐及未入选原因。初期通过预置岗位库运行测试，在接入招聘数据源后使用可追溯的真实岗位数据。

## 分析审核与反馈（计划中）

职业方向推荐、具体岗位分析和多岗位比较统一记录 `AnalysisVersion`。每次生成的草稿为 `PENDING_REVIEW`，用户可确认或拒绝。分析结论的审核结果与候选事实审核独立记录。确认正式分析时，所采用的事实性依据必须已确认并与当前事实修订版本一致。

- `PATCH /api/analysis-versions/{id}/review` 接受确认、拒绝及直接修正等操作，可通过 `conclusionId` 定位特定结论。人工修正保留原始分析及修改来源，涉及事实变化时应先完成对应事实审核。
- `POST /api/analysis-versions/{id}/feedback` 接受分析结论 ID、可选事实 ID、反馈动作和原因。涉及事实引用的反馈需要校验该事实与结论的关联，初版示例如下。

```json
{
  "conclusionId": "career-1",
  "factId": "a7e603e2-6dcc-4c48-a85b-e51dd8c12502",
  "action": "REDUCE_RELEVANCE",
  "reason": "该经历属于课程项目，暂不足以证明生产环境部署能力。"
}
```

反馈动作包括降低相关性、排除该结论的证据引用或提出结论修改意见。事实本身不准确时，使用事实审核或后续的事实修订机制。

- `POST /api/analysis-versions/{id}/reanalyse` 使用当前有效事实及已保存反馈创建新的分析版本，返回新版本 ID 及待审核结果。生成失败保留已有版本及反馈，支持重试。
- `GET /api/analysis-versions/{id}` 返回对应版本的输入事实快照、输出、审核和反馈信息。事实修订或拒绝后，受影响的旧分析应标记为待重新核验，不得直接作为新正式结果使用。

计划中的生成、审核与反馈接口应区分参数无效（`400`）、对象不存在（`404`）、状态或版本冲突（`409`）和 AI 服务调用或输出校验失败（`502`）。先使用同步调用实现基础闭环，正式引入版本化和异步任务时再补充更细的数据契约。

## 面试准备与知识库检索（计划中）

`POST /api/preparations` 接收已确认的目标岗位 ID（`jobId`）、有效分析版本 ID（`analysisVersionId`）及可选面试问题（`question`）。未提供问题时，系统根据岗位要求生成面试准备清单。用户对推荐的确认不构成对新经历的事实确认。

Core API 核验岗位与分析版本的关联，确定当前用户可用的已确认事实及其版本，再调用 `POST /v1/preparations/generate`。FastAPI 根据岗位要求和问题检索相关经历与岗位资料，返回简历优化建议、面试问题、回答建议和复习清单。

| 输出字段 | 含义 |
|---|---|
| `factReferences` | 个人经历引用，包含 `factId`、事实版本和原文证据或人工来源 |
| `knowledgeReferences` | 参考资料引用，包含片段 ID、来源文档、版本和可定位的出处 |
| `missingEvidence` | 缺少有效依据的经历或知识点，以及需要用户补充的信息 |

每条回答建议标明所引用的事实和资料。缺少可用经历时，返回具体缺口及基于岗位要求的复习建议。Core API 在返回前校验引用，若分析依据已变更则返回 `409`，若 AI 返回无法验证的引用则返回 `502`。

## 文档事实提取与查询（已实现）

### POST /api/documents/{id}/facts/extract

请求路径中的 id 为文档 UUID，无需请求体。

处理流程：
读取文档原文 → 调用 AI Service → 校验证据 → 整批保存候选事实。

- 成功：200，返回 FactResponse 数组。
- 文档不存在：404，不调用 AI Service。
- AI 调用失败或证据无效：502，返回安全的 ProblemDetail。
- 新事实的审核状态由 Core API 初始化为 PENDING_REVIEW。
- 整批校验成功后才更新存储；失败时保留原有事实。
- 文档中的事实均处于 PENDING_REVIEW 时，可以重新提取并替换候选事实。
- 文档存在已确认或已拒绝的事实时，再次提取返回 409，并保留已有事实。
- 提取结果写回存储前再次检查审核状态，避免覆盖提取期间产生的审核结果。

### GET /api/documents/{id}/facts

- 文档存在：200，返回已保存的 FactResponse 数组。
- 文档存在但尚未提取：200，返回 []。
- 文档不存在：404。
- 查询不会调用 AI Service。

### FactResponse 字段

| 字段 | 类型 | 含义 |
|---|---|---|
| id | UUID | 候选事实 ID |
| documentId | UUID | 来源文档 ID |
| factType | string | EDUCATION、EXPERIENCE、PROJECT 或 SKILL |
| value | string | 候选事实内容 |
| evidence.sourceText | string | 原文证据片段 |
| evidence.start | integer | 起点，包含 |
| evidence.end | integer | 终点，不包含 |
| confidence | number | AI 置信度，不代表用户确认 |
| status | string | 新提取事实为 PENDING_REVIEW |
| createdAt | string | ISO-8601 创建时间 |

证据位置相对于未经 trim 或其他归一化处理的原始文档，
使用 Unicode 码点索引，区间为 [start, end)。
Java 校验时转换为 UTF-16 索引，保存时仍保留码点索引。

### 当前实现范围

- 文档和候选事实使用内存存储，服务重启后数据清空。
- FastAPI 使用确定性 mock 提取，尚未接入真实 LLM。
- 已完成真实 HTTP 联调。
- 人工确认、修改和拒绝接口已实现。

## 事实人工审核（已实现）

### PATCH /api/facts/{id}/review

路径参数 id 为候选事实 UUID。

请求示例：

```json
{"action": "CONFIRM"}
```

支持的审核动作：

| action | correctedValue | 最终状态 |
|---|---|---|
| CONFIRM | 可省略 | CONFIRMED |
| REJECT | 可省略 | REJECTED |
| CORRECT | 必填且非空白 | CONFIRMED |

修正操作更新事实内容，保留事实 ID、原文证据、
创建时间和原始 AI 置信度。

响应状态：

- 200：审核成功，返回更新后的 FactResponse。
- 400：请求参数不合法。
- 404：候选事实不存在。
- 409：审核状态或内容发生冲突。

相同状态和内容的重复审核具有幂等性。
当前审核结果保存在内存中，服务重启后清空。

该接口当前只支持首次审核及其幂等重试。推荐草稿生成不要求用户提前调用该接口。后续支持事实修订时，将增加人工来源和修订版本记录，并重新核验受影响的分析结果。

## 岗位描述录入与查询（已实现）

### POST /api/jobs

录入公司、岗位名称和岗位描述原文，可同时保存岗位来源链接。

请求示例：

```json
{
  "company": "Example Company",
  "title": "Backend Developer",
  "description": "Required: Java and Spring Boot\nPreferred: SQL",
  "sourceUrl": "https://example.com/jobs/backend-123"
}
```

| 字段 | 类型 | 含义 |
|---|---|---|
| company | string | 必填，非空白的公司名称 |
| title | string | 必填，非空白的岗位名称 |
| description | string | 必填，非空白的岗位描述原文 |
| sourceUrl | string 或 null | 可选的绝对 HTTP/HTTPS 来源链接，须包含有效主机名 |

- 成功：201，返回 JobResponse，包含服务端生成的 UUID 和创建时间。
- 必填字段缺失、空白或来源链接无效：400。
- 岗位描述原文保持不变，包括换行和首尾空白，以便后续定位岗位要求的来源。
- 每次成功创建都会生成独立的岗位 ID，即使公司和岗位名称相同。
- 来源链接仅作为元数据保存，不会发起网络请求。

### GET /api/jobs/{id}

- 岗位存在：200，返回已保存的 JobResponse。
- 合法 UUID 对应的岗位不存在：404。
- 路径参数不是合法 UUID：400。

### JobResponse 字段

| 字段 | 类型 | 含义 |
|---|---|---|
| id | UUID | 岗位 ID |
| company | string | 公司名称 |
| title | string | 岗位名称 |
| description | string | 岗位描述原文 |
| sourceUrl | string 或 null | 岗位来源链接，未提供时为 null |
| createdAt | string | ISO-8601 创建时间 |

当前岗位数据使用内存存储，服务重启后清空。
