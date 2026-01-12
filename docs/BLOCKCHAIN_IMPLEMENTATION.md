# 区块链异步上链功能实施总结

## 实施内容

已完成"对话结束后异步上链"功能的完整实现，包括：

1. ✅ **依赖配置**：添加 BouncyCastle 用于 Keccak256 哈希计算
2. ✅ **异步支持**：启用 Spring Async，配置专用线程池
3. ✅ **区块链配置**：在 application.yml 中添加 RPC、私钥、合约地址配置
4. ✅ **数据模型**：创建 OnchainProof 实体和 Repository
5. ✅ **核心服务**：实现 ProofService 异步上链逻辑
6. ✅ **接口集成**：在 ChatController 中集成异步上链
7. ✅ **验证接口**：完善 VerificationController 实现真正的链上验证
8. ✅ **合约 ABI**：复制 ProofRegistry.json 到 resources
9. ✅ **数据库迁移**：创建 onchain_proof 表结构

## 文件清单

### 新增文件
- `src/main/java/com/trustflow/backend/config/AsyncConfig.java` - 异步线程池配置
- `src/main/java/com/trustflow/backend/model/OnchainProof.java` - 链上证明实体
- `src/main/java/com/trustflow/backend/repo/OnchainProofRepository.java` - 数据仓库
- `src/main/java/com/trustflow/backend/service/ProofService.java` - 上链服务
- `src/main/resources/chain/ProofRegistry.json` - 合约 ABI
- `db/migrations/2025-12-19_add_onchain_proof.sql` - 数据库迁移脚本

### 修改文件
- `pom.xml` - 添加 BouncyCastle 依赖
- `src/main/java/com/trustflow/backend/Application.java` - 添加 @EnableAsync
- `src/main/resources/application.yml` - 添加区块链配置
- `src/main/java/com/trustflow/backend/web/ChatController.java` - 集成 ProofService
- `src/main/java/com/trustflow/backend/web/VerificationController.java` - 实现验证逻辑

## 配置说明

### ⚠️ 重要：.env 文件位置

**项目中有两个 `.env` 文件，用途不同**：

1. **项目根目录 `.env`**（Spring Boot 后端使用）
   - 位置：`TrustFlow-Backend/.env`
   - 用途：运行后端服务
   - 配置项：`DB_PASSWORD`, `JWT_SECRET`, `RPC_URL`, `PRIVATE_KEY`, `CONTRACT_ADDRESS`

2. **`chain/.env`**（Hardhat 合约部署使用）
   - 位置：`TrustFlow-Backend/chain/.env`
   - 用途：部署智能合约
   - 配置项：`RPC_URL`, `DEPLOYER_PRIVATE_KEY`

**注意**：两个 `.env` 可以共享 `RPC_URL`，但私钥可能不同。

### 环境变量配置（推荐使用 .env 文件）

**重要**：`application.yml` 文件**不需要删除**，它包含数据库连接、JPA、日志等非敏感配置。敏感信息（密码、私钥）通过环境变量读取。

#### 方式一：使用 .env 文件（推荐，开发环境）

1. **创建 `.env` 文件**（从 `.env.example` 复制）：
   ```bash
   # Windows PowerShell
   Copy-Item .env.example .env
   ```

2. **编辑 `.env` 文件**，填入真实配置：
   ```env
   # 数据库配置
   DB_PASSWORD=your_actual_password

   # JWT 配置
   JWT_SECRET=your_jwt_secret_key
   JWT_EXP_MINUTES=1440

   # 区块链配置（必须设置）
   RPC_URL=https://eth-sepolia.g.alchemy.com/v2/YOUR_ALCHEMY_KEY
   PRIVATE_KEY=0xYOUR_PRIVATE_KEY
   CONTRACT_ADDRESS=0x0590fEd4085B5fb17C37aE83e43f883183aaeaFD
   ```

3. **自动加载**：项目已添加 `spring-dotenv` 依赖，Spring Boot 会自动加载 `.env` 文件。

#### 方式二：使用系统环境变量（生产环境推荐）

```powershell
# Windows PowerShell
$env:RPC_URL="https://eth-sepolia.g.alchemy.com/v2/YOUR_KEY"
$env:PRIVATE_KEY="0xYOUR_PRIVATE_KEY"
$env:CONTRACT_ADDRESS="0x0590fEd4085B5fb17C37aE83e43f883183aaeaFD"
$env:DB_PASSWORD="your_password"
$env:JWT_SECRET="your_jwt_secret"
```

```bash
# Linux/Mac
export RPC_URL="https://eth-sepolia.g.alchemy.com/v2/YOUR_KEY"
export PRIVATE_KEY="0xYOUR_PRIVATE_KEY"
export CONTRACT_ADDRESS="0x0590fEd4085B5fb17C37aE83e43f883183aaeaFD"
export DB_PASSWORD="your_password"
export JWT_SECRET="your_jwt_secret"
```

#### 配置优先级

Spring Boot 按以下优先级读取配置：
1. 系统环境变量（最高优先级）
2. `.env` 文件（如果存在）
3. `application.yml` 中的默认值

**安全提示**：
- ✅ `.env` 文件已在 `.gitignore` 中，不会被提交到 Git
- ✅ `.env.example` 是模板文件，可以提交到 Git（不包含真实值）
- ❌ **绝对不要**在 `application.yml` 中直接写入私钥或密码

### 数据库迁移

执行以下 SQL 创建 `onchain_proof` 表：

```sql
-- 运行 db/migrations/2025-12-19_add_onchain_proof.sql
```

或者让数据库管理员执行该迁移脚本。

## 工作流程

### 1. 生成内容并上链

```
用户请求 → ChatController.completions()
  ↓
生成内容（文本/图像）
  ↓
保存 GenerationRecord（tx_hash 初始为 null）
  ↓
异步调用 ProofService.submitProofAsync()
  ├─ 计算内容 keccak256 哈希
  ├─ 构建 storeProof 函数调用
  ├─ 发送交易到区块链
  ├─ 保存 OnchainProof（status: pending）
  ├─ 等待交易确认
  └─ 更新 OnchainProof（status: succeeded/failed）
  ↓
异步更新 GenerationRecord.tx_hash
  ↓
返回响应给前端（tx_hash 可能为 null，后续异步更新）
```

### 2. 验证链上交易

```
GET /verify/tx/{tx_hash}
  ↓
查询 OnchainProof 表
  ↓
查询关联的 GenerationRecord
  ↓
通过 RPC 查询链上交易详情
  ↓
返回完整验证信息
```

## 测试步骤

### 1. 准备环境

**重要**：确保在**项目根目录**创建 `.env` 文件（不是 `chain/.env`）

```bash
# 方式一：使用 .env 文件（推荐）
# 1. 复制模板文件
cp .env.example .env

# 2. 编辑 .env 文件，填入真实配置
# RPC_URL=https://eth-sepolia.g.alchemy.com/v2/YOUR_KEY
# PRIVATE_KEY=0xYOUR_PRIVATE_KEY
# DB_PASSWORD=your_password

# 方式二：使用环境变量（Linux/Mac）
export RPC_URL="https://eth-sepolia.g.alchemy.com/v2/YOUR_KEY"
export PRIVATE_KEY="0xYOUR_PRIVATE_KEY"
export CONTRACT_ADDRESS="0x0590fEd4085B5fb17C37aE83e43f883183aaeaFD"
export DB_PASSWORD="your_password"

# Windows PowerShell
$env:RPC_URL="https://eth-sepolia.g.alchemy.com/v2/YOUR_KEY"
$env:PRIVATE_KEY="0xYOUR_PRIVATE_KEY"
$env:CONTRACT_ADDRESS="0x0590fEd4085B5fb17C37aE83e43f883183aaeaFD"
$env:DB_PASSWORD="your_password"

# 3. 确保测试账户有足够的 Sepolia ETH（用于支付 gas）
# 可以从 https://sepoliafaucet.com/ 获取测试币

# 4. 执行数据库迁移
psql -h 47.99.109.127 -U tf_dev -d trustflow_db -f db/migrations/2025-12-19_add_onchain_proof.sql
```

### 2. 启动后端

```bash
mvn clean install -DskipTests
mvn spring-boot:run
```

### 3. 测试上链流程

使用 Postman 或 curl 发送请求：

```bash
# 1. 登录获取 token（使用现有接口）
POST /auth/login
...

# 2. 创建会话
POST /sessions
Authorization: Bearer <token>
...

# 3. 发送对话请求（触发上链）
POST /chat/completions
Authorization: Bearer <token>
{
  "session_id": 1,
  "prompt": "测试内容",
  "model": "gpt-4"
}
```

### 4. 验证上链结果

```bash
# 1. 检查数据库
# 查看 onchain_proof 表是否有新记录
SELECT * FROM onchain_proof ORDER BY created_at DESC LIMIT 1;

# 2. 查看 generation_records 表的 tx_hash 是否已更新
SELECT record_id, tx_hash, content FROM generation_records ORDER BY created_at DESC LIMIT 1;

# 3. 通过 API 验证
GET /verify/tx/{tx_hash}
# 应返回包含链上信息的 JSON

# 4. 在 Etherscan 查看
# 访问 https://sepolia.etherscan.io/tx/{tx_hash}
```
