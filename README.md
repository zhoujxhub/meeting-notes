# AI 会议纪要自动生成系统

> 上传会议录音 → Whisper 转文字 → LLM 自动生成结构化纪要（要点 / 待办 / 决策）
> 技术栈：Spring Boot 3 + DeepSeek API（Whisper 走 OpenAI API）+ MySQL

## MVP 范围（3 天能做完）

### API 列表
| 方法 | 路径 | 功能 |
|---|---|---|
| POST | `/api/meeting/upload` | 上传音频文件（mp3/wav/m4a），返回 meetingId |
| GET | `/api/meeting/{id}` | 查询纪要状态（processing / done / failed） |
| GET | `/api/meeting/{id}/transcript` | 获取 Whisper 转写原文 |
| GET | `/api/meeting/{id}/summary` | 获取 LLM 生成的结构化纪要（JSON） |
| GET | `/api/meeting/{id}/export.md` | 导出 Markdown |
| GET | `/api/meeting/{id}/export.pdf` | 导出 PDF |

### 数据模型
```sql
CREATE TABLE meeting (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  title VARCHAR(255),
  audio_path VARCHAR(512),
  duration_sec INT,
  status VARCHAR(32),       -- processing / done / failed
  transcript TEXT,          -- Whisper 原文
  summary JSON,             -- {keyPoints: [], todos: [], decisions: []}
  error_msg TEXT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE meeting_speaker (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  meeting_id BIGINT,
  speaker_label VARCHAR(32), -- "说话人1" / "说话人2"
  content TEXT,
  timestamp_sec INT
);
```

### 项目结构
```
meeting-notes/
├── src/main/java/com/example/meeting/
│   ├── MeetingNotesApplication.java
│   ├── controller/
│   │   └── MeetingController.java
│   ├── service/
│   │   ├── AudioService.java      -- 上传 / 存储 / 元数据
│   │   ├── WhisperService.java    -- Whisper API 调用（转写）
│   │   ├── SummaryService.java    -- DeepSeek API（摘要 + 待办抽取）
│   │   └── ExportService.java     -- Markdown / PDF 导出
│   ├── repository/
│   │   ├── MeetingRepository.java
│   │   └── SpeakerRepository.java
│   ├── entity/
│   │   ├── Meeting.java
│   │   └── Speaker.java
│   ├── dto/
│   │   ├── MeetingSummary.java    -- {keyPoints, todos, decisions}
│   │   └── MeetingStatus.java
│   └── config/
│       └── AppConfig.java         -- RestTemplate / 异步线程池
├── src/main/resources/
│   ├── application.yml
│   └── schema.sql
└── pom.xml
```

### 三个核心 Prompt

**Prompt 1：结构化纪要生成**
```
你是一个会议纪要助理。请根据以下会议转写原文，生成结构化纪要。
输出 JSON 格式，包含：
{
  "keyPoints": ["要点1", "要点2", ...],        // 3-8 条，每条不超过 30 字
  "todos": [                                    // 待办事项
    {"task": "要做什么", "owner": "谁做", "deadline": "截止日期，没说就填null"}
  ],
  "decisions": ["决策1", "决策2", ...],         // 已达成的决定
  "summary": "一句话总结整场会议，不超过 50 字"
}

会议转写原文：
{{transcript}}
```

**Prompt 2：待办事项兜底提取**（当 JSON 格式不规整时）
```
从以下会议原文中，提取所有待办事项。
待办的特征：某人承诺要做某事、分配了任务、有截止日期或隐含的时间压力。
输出 JSON 数组，每项包含 task、owner、deadline（可以是 null）。

原文：
{{transcript}}
```

**Prompt 3：Markdown 格式化**
```
把以下 JSON 格式的会议纪要转成 Markdown。
格式：
# 会议纪要
## 📌 一句话总结
{{summary}}

## 🔑 关键要点
- {{keyPoint1}}
- {{keyPoint2}}

## ✅ 待办事项
| 待办 | 负责人 | 截止日期 |
|---|---|---|
| {{task}} | {{owner}} | {{deadline}} |

## 🎯 已达成决策
- {{decision1}}
- {{decision2}}

JSON 输入：
{{summaryJson}}
```

### 接口调用流程
```
POST /api/meeting/upload
  → 保存音频到 ./uploads/
  → 写入 meeting(status=processing)
  → 异步线程：
     1. Whisper API 转写（POST https://api.openai.com/v1/audio/transcriptions）
     2. 摘要 Service 调 DeepSeek，传入 transcipt + Prompt 1
     3. 解析 JSON → 存 summary 字段
     4. 更新 meeting(status=done)
  → 返回 meetingId
```

### MVP 边界（不做）
- ❌ 实时增量转写（V2 再加）
- ❌ 说话人分离（pyannote 需要额外部署，V2 加）
- ❌ Web 前端界面（先做 API + curl 验证）
- ❌ 本地 Whisper（先走 OpenAI API，免费额度够开发）
- ❌ PDF 自定义样式（用 Markdown 转 PDF 的简单方案）

### 面试能讲的东西
1. **异步任务处理**：上传接口立即返回 meetingId，后台线程池跑转写+摘要，前端轮询状态
2. **JSON 容错解析**：LLM 输出不一定合法 JSON，需要正则兜底 + Prompt 约束 + 重试
3. **API 超时处理**：Whisper 长音频转写可能 >60s，用连接超时/读取超时分离 + 异步回调
4. **Prompt 工程实践**：三层 Prompt（主摘要 + 兜底提取 + Markdown 格式化），失败时降级

### 后续迭代（简历写完再补）
- V2：实时增量转写 + 说话人分离（pyannote）
- V3：待办事项自动推飞书提醒
- V4：多人协作 + 会议历史对比

## 环境准备

需要两个 API Key：
1. **OpenAI API Key** — 用 Whisper 转写（`https://api.openai.com/v1/audio/transcriptions`，model=`whisper-1`）
2. **DeepSeek API Key** — 用 v3 做摘要（`https://api.deepseek.com/v1/chat/completions`，model=`deepseek-chat`）

> Whisper 也可以走 DeepSeek 的语音 API，或者用本地 whisper.cpp。MVP 先用 OpenAI API 最快。
