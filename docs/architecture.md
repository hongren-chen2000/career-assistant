# Architecture

## 目标系统架构

```text
Vue 3 Web (Resume / Preferences / Review)
    |
    v
Spring Boot Core API ---- PostgreSQL (Documents / Facts / Jobs / Analysis versions)
    |                ---- Redis (Task state / Cache, as needed)
    v
FastAPI AI Service ---- Configurable LLM Provider (Mock / Real model)
    |              ---- Job source adapters (Local catalog / Available recruitment sources)
    |              ---- Interview RAG (Confirmed facts / Job knowledge)
    |              ---- Evaluation
    v
Agent workflow: Evidence extraction -> Profile / Career recommendation
                -> Job discovery / Requirement extraction -> Matching
                -> Human feedback / Re-analysis -> Preparation

Spring Boot Actuator/Micrometer ---> Prometheus ---> Grafana
```

当前已实现 Spring Boot、FastAPI、Java→Python HTTP 调用、内存存储及候选事实审核。LLM、Agent、岗位检索、版本持久化、面试知识库与 RAG、前端和监控是目标架构的一部分，将分阶段实现。

## 设计原则

- Spring Boot 负责业务对象、权限、文档与岗位入库、审核状态、分析版本及持久化。用户通过 Core API 提交材料、获取分析结果和反馈。
- FastAPI 负责文本处理、模型调用、职业推荐、岗位检索工具、匹配分析、重新分析及评测，并将结构化候选结果返回 Core API。外部岗位检索结果通过 Core API 校验并保存为 `JobDescription`。
- Agent 可以基于未审核的候选事实生成分析草稿。Core API 管理事实和分析各自的审核状态，并验证依据及版本一致性。模型不得自行批准事实或推荐结果。
- 模型供应商通过可配置接口隔离，保留独立运行的 deterministic mock 模式，用固定输入和输出测试接口、证据校验和业务流程。
- 日志不得记录完整简历、邮箱、电话等敏感信息。
- Core API 负责记录跨服务调用指标；FastAPI 不负责伪造 Java 侧业务指标。
- 岗位匹配先执行硬性条件检查，再进行带证据的维度评分和推荐排序。
- 实际岗位检索使用岗位库或可用招聘信息源，并记录来源链接、采集时间及必要的来源标识。LLM 生成的职业名称可作为搜索依据，具体岗位必须由岗位数据支持。
- 监控日志只保留请求 ID、目标接口、状态、耗时和错误类型。

## 业务流程与服务交互

```mermaid
sequenceDiagram
    actor User as 求职者
    participant Core as Spring Boot Core API
    participant AI as FastAPI AI Service
    participant Sources as 岗位库或招聘数据源
    participant Knowledge as 面试知识库
    User->>Core: 提交简历文本和可选求职偏好
    Core->>AI: 请求事实提取
    AI-->>Core: 候选事实和原文证据
    Core->>Core: 校验并保存事实，初始化审核状态
    Core->>AI: 提交简历、事实快照及偏好，生成职业方向
    AI-->>Core: 综合分析及方向推荐草稿
    Core-->>User: 展示方向、理由、证据和不确定性
    opt 用户调整职业方向
        User->>Core: 提交职业方向反馈
        Core->>AI: 应用反馈重新分析
        AI-->>Core: 更新后的方向推荐草稿
        Core-->>User: 展示新版本
    end
    opt 用户选择感兴趣的方向
        User->>Core: 提交职业方向选择
    end
    Core->>AI: 请求候选岗位检索
    AI->>Sources: 查询相关岗位
    Sources-->>AI: JD 及来源信息
    AI-->>Core: 候选岗位及来源
    Core->>Core: 校验来源并保存岗位
    Core->>AI: 提交候选事实快照和岗位数据，解析 JD 并匹配
    AI-->>Core: 匹配分析与推荐草稿
    Core-->>User: 展示推荐选项及分析依据
    loop 按需审核和反馈
        User->>Core: 审核事实或反馈分析结论
        Core->>AI: 提交当前有效事实及反馈重新分析
        AI-->>Core: 新候选结果
        Core->>Core: 校验证据并保存新版本
        Core-->>User: 展示更新后的分析结果
    end
    User->>Core: 确认目标岗位与相关分析
    User->>Core: 请求面试准备清单或提交面试问题
    Core->>AI: 提交目标岗位、有效分析版本、可用事实范围和可选问题
    AI->>Knowledge: 按岗位和面试问题检索相关经历及资料
    Knowledge-->>AI: 返回带来源和版本的片段
    AI-->>Core: 返回简历优化和带引用的面试准备建议
    Core->>Core: 核验事实状态、版本和引用
    Core-->>User: 返回准备清单或回答建议及出处
```

职业方向推荐可独立完成。岗位数据源不可用时，系统保留已经完成的职业分析，显示数据来源不足，并允许重试或手动提供岗位。初期用同步调用和预置岗位样例跑通业务，后续再接入异步任务、LangGraph 工作流及中断恢复，避免一次引入过多依赖。

## 证据、审核与分析版本

### 事实状态

`PENDING_REVIEW`、`CONFIRMED`、`REJECTED` 仍沿用现有事实状态及审核接口。预分析可引用前两种状态，正式结果中的事实性判断需要已确认依据。拒绝的事实不进入新的分析输入，也不得因为原文仍存在而被模型重新当作有效依据。

证据区间继续使用相对于原始文档的 Unicode 码点索引 `[start, end)`。Spring Boot 校验引用片段与原文是否一致，对人工补充或修正额外记录来源。位置匹配和模型置信度不能替代语义核验与用户审核。

### 分析状态与版本

分析版本独立记录 `PENDING_REVIEW`（等待审核）、`CONFIRMED`（用户已确认）和 `REJECTED`（用户已拒绝）。当分析依据被修改或拒绝时，受影响的结果标记为需要重新核验，历史版本保留原审核记录。确认分析时检查引用的事实状态和版本是否仍然有效。

每个分析版本持有输入事实的快照（包括 ID、内容、证据及审核状态）、用户偏好、岗位数据引用（如适用）、分析结论与证据关联、模型或 mock 执行信息及反馈记录。分析结论标识用于定位用户对特定证据或结论的反馈。

重新分析保留旧版本并创建新草稿。对证据的反馈由 Agent 通过证据筛选、相关性排序及结构化提示应用，Core API 在保存时检查新结果是否引用了被拒绝或排除的事实，避免反馈丢失。重新分析失败保留已有版本与反馈，由用户重试。生成期间若相关事实或反馈已更新，应检查输入版本并拒绝将过期结果直接作为最新正式结果。

当前事实审核完成后重新提取会返回 `409`，已审核事实的冲突操作也会被拒绝。这些现有约束在引入事实修订记录前继续有效。重新分析基于保存的当前有效事实，可以独立于重新提取执行。在支持二次事实修订或重新提取时，增加事实版本与人工修改记录，保留来源及既有审核历史。

## 面试准备 RAG（计划中）

职业方向推荐直接分析整份简历。面试准备时，用户已选定目标岗位，系统可以围绕具体问题从多份材料中查找相关内容。岗位库用于查找招聘职位，面试知识库用于查找回答问题所需的经历和参考资料。

1. **建立索引**。Core API 提供已确认事实及其版本，FastAPI 将个人经历和岗位资料分别整理为可检索片段。每个片段保留来源、版本及所属用户或岗位。初版计划为片段生成向量（embedding），用 PostgreSQL 的 pgvector 扩展存储和检索向量。
2. **检索材料**。Core API 根据当前用户和有效分析版本确定可用事实范围。FastAPI 根据目标岗位要求和面试问题检索相关片段，个人经历限定在当前用户的有效 `CONFIRMED` 事实内。事实修订或拒绝后，旧版本立即失去检索资格，即使索引仍在更新。
3. **生成与核验**。FastAPI 用检索结果生成面试问题、回答建议和复习清单。个人经历引用 `factId` 及对应的 `EvidenceSpan` 或人工来源，岗位资料引用 `RetrievedSource`。Core API 校验引用归属、审核状态及版本。缺少有效经历时，提示用户补充信息，仍可根据岗位要求给出复习建议。

## 后续实施顺序

1. 封装真实 LLM Provider，实现整份简历事实提取，保留 mock 模式和现有 HTTP 契约，增强模型结构化输出及证据验证。
2. 新增综合分析、职业方向推荐及版本草稿。扩展 `AiServiceClient`，让推荐可引用已保存事实的 ID 及审核状态。
3. 建立可检索的岗位库和岗位来源适配器，扩展现有 `JobDescription`，实现 JD 要求提取、硬性条件检查及 Top-N 排序。
4. 实现分析结论审核、证据反馈、重新分析与事实修订，补充分析版本和持久化能力。
5. 使用 LangGraph 编排服务调用与人工审核流程，按需要增加任务状态存储和恢复机制。建立个人经历库和岗位知识库，实现面试准备 RAG 与引用校验。
6. 持续完善评测、安全控制、可观测性、前端和部署。

## 可观测性最小闭环

- Actuator 提供健康信息和 Prometheus 指标端点。
- Micrometer 统计 Java→Python 调用次数、结果和耗时分布。
- Prometheus 定时抓取 Core API。
- Grafana 展示调用量、成功率、P95 延迟和错误数。
- 故障演练通过停止 Python 服务验证错误处理、日志和指标，不记录请求正文。
