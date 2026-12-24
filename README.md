# Career Assistant

一个证据可追溯的个人 AI 求职 Agent。项目目标是从简历出发，主动推荐职业方向及匹配的招聘岗位，形成带证据的分析草稿，由用户审核、反馈并选择目标岗位，最终获得简历优化和面试准备建议。

产品需求、服务职责与接口设计分别见 [PRD](docs/PRD.md)、[架构设计](docs/architecture.md) 和 [接口契约](docs/api-contract.md)。已实现功能和后续目标以接口契约及下方开发路线为准。

## 第一阶段目标

- 接收简历文本及可选求职偏好，提取教育、工作、项目和技能事实，并返回原文证据。
- 综合分析整份简历，生成带证据的职业方向推荐草稿，无需用户提前提供岗位 JD。
- 从有来源的岗位数据中检索和比较具体招聘岗位，允许用户主动补充岗位信息。
- 支持同一公司多岗位比较、硬性条件筛选与前 N 个投递推荐。
- 区分事实、推断和建议，显式展示未审核的依据和不确定性。
- 由用户确认、修正或拒绝事实和推荐结论，支持通过反馈生成新分析版本。
- 为用户确认的目标岗位生成简历优化建议。面试准备阶段引入检索增强生成（RAG），从个人经历库和岗位知识库检索相关材料，生成带出处的面试问题、回答建议和复习清单。
- 建立可重复运行的评测集，记录证据覆盖率和无依据生成率。
- 为 Java→Python 调用链增加 Actuator、Prometheus、Grafana 和脱敏故障日志。

## 目录

```text
apps/web/                 前端应用，第二阶段使用 Vue 3
services/core-api/        Spring Boot 业务 API
services/ai-service/      FastAPI AI 服务
docs/                     PRD、架构和接口文档
evals/                    评测样例与指标
infra/                    Docker 与部署配置
```

## 当前可运行模块

- Spring Boot 已实现简历文本管理、候选事实提取与查询、证据位置校验、事实审核以及岗位描述录入和查询。
- Java→Python HTTP 客户端已实现，可调用 FastAPI 并处理超时及服务请求错误。
- FastAPI 已提供健康检查及确定性 mock 事实提取，目前仅提取首行非空文本。真实 LLM、职业方向推荐、岗位检索、推荐审核、多轮分析、面试知识库和 RAG 仍属于后续开发内容。
- 业务数据目前使用内存存储，服务重启后清空。PostgreSQL 和 Redis 已有本地容器配置，尚未接入业务流程。

### Spring Boot API

```powershell
cd services/core-api
mvn spring-boot:run
```

健康检查：`GET http://localhost:8080/api/health`

### FastAPI AI 服务

```powershell
cd services/ai-service
python -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8001
```

健康检查：`GET http://localhost:8001/health`

第一版事实提取接口使用本地规则模拟输出，不依赖付费模型或 API Key。后续接入可配置的 LLM Provider，并保留 mock 模式用于自动化测试。

## 开发路线

| 阶段 | 开发内容 | 状态 |
|---|---|---|
| 1 | Spring Boot、FastAPI 基础结构与 HTTP 通信 | 已完成 |
| 2 | 简历管理、mock 事实提取、证据校验与基础事实审核 | 已完成 |
| 3 | 岗位描述录入与查询 | 已完成 |
| 4 | 真实 LLM 接入与整份简历的结构化事实提取 | 下一步 |
| 5 | 简历综合分析及职业方向推荐草稿 | 计划中 |
| 6 | 岗位库检索、JD 解析、匹配排序，再接入招聘信息源 | 计划中 |
| 7 | 推荐审核、证据反馈、分析版本与持久化 | 计划中 |
| 8 | Agent 工作流编排、简历优化、个人经历库与岗位知识库、面试准备 RAG | 计划中 |
| 9 | 可重复评测、前端、可观测性、Docker 部署与演示 | 计划中 |

RAG 首先用于面试准备。用户选定岗位后，系统根据面试问题检索已确认的个人经历和相关岗位资料，并在回答建议中标明出处。详见[面试准备需求](docs/PRD.md#面试准备与知识库)和[检索与生成流程](docs/architecture.md#面试准备-rag计划中)。

持续为各阶段补充自动化测试和评测样例。版本化及 PostgreSQL 持久化可以在推荐审核功能开发过程中引入，后续视任务执行需要接入 Redis。
