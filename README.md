# TrustFlow-backend

面向 AIGC 全链路可信溯源的后端服务，涵盖 Web3 钱包签名登录、知识库 RAG、隐形水印与链上存证等核心能力。本项目为 TrustFlow 系统的后端实现，基于 Spring Boot 构建，集成了以太坊区块链（Sepolia 测试网）与 SiliconFlow 大模型服务。

## 技术栈

- **后端框架**：Spring Boot 3.3.x（Java 21）
- **数据库**：PostgreSQL 15 + `pgvector`（向量存储与检索）
- **区块链**：Ethereum (Sepolia) + Hardhat (合约部署) + Web3j (Java 交互)
- **认证与安全**：Web3 钱包签名（MetaMask `personal_sign`）、JWT（HMAC256）
- **模型服务**：SiliconFlow API (LLM: GLM-4.5, Image: FLUX.1-schnell)
- **核心算法**：
  - **RAG**：文档切片、Embedding、向量相似度检索 (Cosine Similarity)
  - **可信溯源**：Keccak-256 (文本哈希链)、SHA-256 (图像指纹)、隐形水印映射
  - **验证**：语义相似度检测、水印提取与链上比对

## 项目目录结构

```
trustflow-backend/ (项目根目录)
├─ src/ (源码)
│  ├─ main/ (生产代码)
│  │  ├─ java/ (Java 源码)
│  │  │  └─ com/
│  │  │     └─ trustflow/
│  │  │        └─ backend/ (后端包根)
│  │  │           ├─ Application.java (应用入口)
│  │  │           ├─ config/ (全局配置)
│  │  │           ├─ core/ (安全/认证核心)
│  │  │           ├─ dto/ (数据传输对象)
│  │  │           ├─ model/ (JPA 实体)
│  │  │           ├─ repo/ (JPA 仓库)
│  │  │           ├─ service/ (业务服务：Auth, Llm, Image, Proof, Watermark, RAG等)
│  │  │           └─ web/ (REST 控制器)
│  │  │              ├─ AuthController.java (认证)
│  │  │              ├─ SessionController.java (会话管理)
│  │  │              ├─ ChatController.java (对话/生成/上链)
│  │  │              ├─ DocumentsController.java (知识库管理)
│  │  │              └─ VerificationController.java (溯源验证)
│  │  └─ resources/ (资源/配置)
│  │     └─ application.yml (应用配置)
├─ db/ (数据库脚本与迁移)
├─ chain/ (智能合约项目)
├─ generate-image/ (本地图像生成存储)
└─ README.md (项目说明)
```

## 配置与约束

### 配置文件说明

- **`application.yml`**：包含非敏感配置（数据库连接 URL、JPA 设置、日志级别等）
- **`.env` 文件**：存储敏感信息（密码、私钥），**不会提交到 Git**
  - **位置**：项目根目录
  - **`chain/.env`**：chain 目录下的 `.env` 用于 Hardhat 合约部署（独立配置）

### 关键配置项

- **数据库**：PostgreSQL 需安装 `vector` 插件。
  - 用户：`tf_dev`
  - 密码：通过环境变量 `DB_PASSWORD` 设置
- **JWT**：`security.jwt.secret` 通过环境变量 `JWT_SECRET` 设置
- **区块链**：
  - `RPC_URL`：以太坊 RPC 节点地址（Alchemy/Infura）
  - `PRIVATE_KEY`：服务账号私钥（用于自动上链存证）
  - `CONTRACT_ADDRESS`：已部署的 ProofRegistry 合约地址
- **SiliconFlow**：
  - `SILICONFLOW_API_KEY`：模型服务密钥

## 已完成的核心功能

### 1. 认证与会话

- **Web3 登录**：前端使用 MetaMask 对 nonce 签名，后端校验并颁发 JWT。
- **会话管理**：创建会话、历史记录查询（包含 RAG 引用源和区块链交易哈希）。

### 2. AIGC 对话与生成 (Chat)

- **文本对话**：
  - 集成 GLM-4.5 模型。
  - **RAG 增强**：自动检索知识库相关片段，构建 Prompt 上下文。
  - **哈希链存证**：每条回复生成 Keccak-256 哈希，并链接上一条消息的 TxHash（`parent_tx_hash`），形成不可篡改的对话链。
  - **异步上链**：生成完成后自动将哈希提交至以太坊。
- **图像生成**：
  - 集成 FLUX.1-schnell 模型。
  - **隐形水印**：生成后自动计算图像指纹（SHA-256），建立指纹与交易哈希的映射关系。
  - **存证**：图像元数据与指纹摘要上链。

### 3. 知识库 (RAG)

- **文档处理**：支持 PDF/TXT 上传，自动解析并按段落切片。
- **向量化**：使用 Embedding 模型将文本块转为向量，存入 `pgvector`。
- **源文件存证**：原始文件哈希（FileHash）上链，确保知识源未被篡改。

### 4. 验证与溯源 (Verification)

- **文本验证**：
  - **语义比对**：计算输入文本与库中记录的相似度。
  - **精确溯源**：若完全匹配，返回完整的对话链（Dialog Chain）和引用来源（Citations）。
- **图像验证**：
  - **水印提取**：通过图像指纹反查生成记录。
  - **链上验证**：返回区块链浏览器链接，证明内容由 TrustFlow 生成且未被篡改。

## API 概览

所有接口前缀：`/api/v1`

| 模块          | 方法   | 路径                      | 描述                                   |
| ------------- | ------ | ------------------------- | -------------------------------------- |
| **Auth**      | POST   | `/auth/nonce`             | 获取登录随机数                         |
|               | POST   | `/auth/login`             | 提交签名登录                           |
| **Session**   | POST   | `/sessions`               | 创建新会话                             |
|               | GET    | `/sessions`               | 获取会话列表                           |
|               | GET    | `/sessions/{id}/history`  | 获取历史记录（含引用与 TxHash）        |
| **Chat**      | POST   | `/chat/completions`       | 发送对话（支持文本/生图模式）          |
| **Documents** | POST   | `/documents/upload`       | 上传文档（自动索引与上链）             |
|               | GET    | `/documents`              | 文档列表                               |
|               | DELETE | `/documents/{id}`         | 删除文档                               |
|               | GET    | `/documents/{id}/preview` | 预览文档内容                           |
| **Verify**    | POST   | `/verify/check`           | 验证文本或图片（参数 type=text/image） |

## 本地运行与测试

### 1. 环境准备

确保已安装 Java 21, Maven, PostgreSQL (with pgvector)。

配置环境变量（参考 `.env.example`）：

```bash
# Windows PowerShell
$env:DB_PASSWORD="your_db_password"
$env:JWT_SECRET="your_jwt_secret"
$env:RPC_URL="https://eth-sepolia.g.alchemy.com/v2/..."
$env:PRIVATE_KEY="0x..."
$env:SILICONFLOW_API_KEY="sk-..."
```

### 2. 启动应用

本项目推荐使用 **IntelliJ IDEA** 进行开发与运行：

1. 使用 IDEA 打开 `trustflow-backend` 目录。
2. 等待 Maven 依赖加载完成。
3. 找到主类 `src/main/java/com/trustflow/backend/Application.java`。
4. 点击运行 (Run 'Application')。

### 3. 测试流程

1. **登录**：前端连接 MetaMask 钱包进行签名登录（调用 `/auth/nonce` 获取随机数 -> 用户签名 -> 调用 `/auth/login` 验证签名并获取 Token）。
2. **上传知识库**：调用 `/documents/upload` 上传 PDF 资料。
3. **对话**：调用 `/chat/completions` 提问（触发 RAG）或要求生图。
4. **验证**：将生成的内容（文本/图片）传回 `/verify/check` 进行溯源检查。
