# TrustFlow 后端联调测试指南

## 一、准备工作（必须完成）

### 0️⃣ 修复 PowerShell 编码问题（可选但推荐）

如果 PowerShell 显示中文乱码，请先执行以下命令：

```powershell
# 方法 1：临时设置编码（推荐）
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

# 方法 2：使用 chcp 命令
chcp 65001

# 方法 3：使用 Windows Terminal（最佳方案）
# 下载安装 Windows Terminal，它默认支持 UTF-8
# https://aka.ms/terminal
```

**或者直接运行修复脚本：**
```powershell
.\fix_encoding.ps1
```

### 1️⃣ 启动后端服务

```bash
# 确保已编译
mvn clean package

# 启动服务
java -jar target/trustflow-backend-0.0.1-SNAPSHOT.jar
```

**✅ 成功标志：**
```
Tomcat started on port 8080
Started Application
```

### 2️⃣ 准备钱包地址（MetaMask）

- 打开 MetaMask 浏览器扩展
- 复制你的钱包地址（例如：`0x373f714b2fad387c1aac6f2ee4ed8ba9770fc703`）
- ⚠️ **钱包无需有 ETH，只是签名，不发交易**

### 3️⃣ 准备测试文件

在项目根目录准备一个测试 PDF 文件：`test.pdf`

---

## 二、获取 Token（最关键部分）

⚠️ **没有 token，后面所有接口都会 401 / 400**

### ✅ Step 1：获取 nonce（PowerShell）

在 PowerShell 中执行：

```powershell
$baseUrl = "http://localhost:8080/api/v1"
$walletAddress = "0x373f714b2fad387c1aac6f2ee4ed8ba9770fc703"  # 替换为你的地址

$nonceResponse = Invoke-RestMethod `
  -Uri "$baseUrl/auth/nonce" `
  -Method POST `
  -ContentType "application/json" `
  -Body (@{
    wallet_address = $walletAddress
  } | ConvertTo-Json)

$nonce = $nonceResponse.nonce
Write-Host "Nonce:" $nonce
```

**✅ 成功标志：**
```
Nonce: AfCN7Q1RdH_837geW6oQECcGWt5b1ki5
```

### ✅ Step 2：用 MetaMask 签名 nonce（浏览器）

**方法（推荐，最不容易出错）**

1. **确认 `sign.html` 文件位置**
   - 文件应该在项目根目录：`C:\Users\15945\Desktop\大三_上\Courses\区块链\TrustFlow-Backend\sign.html`
   - 如果不在，请检查文件位置

2. **在项目根目录启动 Python 服务器**
   
   **重要：必须在项目根目录（包含 sign.html 的目录）执行！**
   
   ```powershell
   # 方法 1：使用 PowerShell（推荐）
   cd C:\Users\15945\Desktop\大三_上\Courses\区块链\TrustFlow-Backend
   python -m http.server 8000
   
   # 或者方法 2：使用 Python 3
   python3 -m http.server 8000
   ```
   
   **✅ 成功标志：**
   ```
   Serving HTTP on :: port 8000 (http://[::]:8000/) ...
   ```

3. **浏览器打开签名页面**
   ```
   http://localhost:8000/sign.html
   ```
   
   ⚠️ **如果出现 404 错误：**
   - 确认 Python 服务器在项目根目录启动
   - 确认 `sign.html` 文件在项目根目录
   - 尝试访问 `http://localhost:8000/` 查看文件列表
   - 或者直接打开文件：在文件资源管理器中双击 `sign.html`（但这种方式可能无法使用 MetaMask）

4. **页面操作步骤：**
   
   a. **检查 MetaMask 状态**
      - 页面顶部会显示 MetaMask 状态
      - ✅ 绿色 = MetaMask 已检测到
      - ❌ 红色 = MetaMask 未安装或未启用
   
   b. **连接 MetaMask（重要！）**
      - 点击 **"1. 连接 MetaMask"** 按钮
      - MetaMask 会弹出连接请求
      - 点击 **"连接"** 或 **"Connect"**
      - 页面会显示已连接的钱包地址
      - 钱包地址会自动填充到输入框
   
   c. **输入信息**
      - 确认钱包地址已自动填充（或手动输入）
      - 输入刚才获取的 `nonce`
   
   d. **签名**
      - 点击 **"2. Sign Message"** 按钮
      - MetaMask 会弹出签名请求
      - 查看要签名的消息（应该是 nonce）
      - 点击 **"签名"** 或 **"Sign"**

5. **获取签名结果**
   - 页面会显示签名结果（0x 开头）
   - 签名会自动复制到剪贴板
   - 浏览器控制台（F12）也会输出签名

👉 **复制整个 signature（0x 开头）**

⚠️ **如果 MetaMask 没有弹窗：**
- 检查浏览器是否安装了 MetaMask 扩展
- 检查 MetaMask 是否已启用（浏览器扩展管理）
- 检查浏览器是否阻止了弹窗（查看地址栏的弹窗阻止图标）
- 打开浏览器控制台（F12）查看是否有错误信息
- 尝试刷新页面后重试

- 可以尝试chrome

### ✅ Step 3：登录换取 Token（PowerShell）

```powershell
$signature = "0x4be1e7e178040ce9966cc4699dc625fff5c18edcebb7bf332053539465fbca0065387d0764409ce0a72cbb2f10e3ae8f22323b2998f9b2fec24dd2c0c9215b4e1b"  # 替换为你的签名

$loginResponse = Invoke-RestMethod `
  -Uri "$baseUrl/auth/login" `
  -Method POST `
  -ContentType "application/json" `
  -Body (@{
    wallet_address = $walletAddress
    nonce = $nonce
    signature = $signature
  } | ConvertTo-Json)

$token = $loginResponse.access_token
Write-Host "Token:" $token

# 保存 token 供后续使用
$global:token = $token
```

**✅ 成功标志：**
```
Token: eyJhbGciOiJIUzI1NiJ9.xxxxx
```

⚠️ **这个 token 后面所有接口都要用**

---

## 三、测试 1：对话异步上链

### Step 4：创建会话

```powershell
$sessionResponse = Invoke-RestMethod `
  -Uri "$baseUrl/sessions" `
  -Method POST `
  -Headers @{
    Authorization = "Bearer $token"
  } `
  -ContentType "application/json" `
  -Body (@{
    title = "BE-4 联调测试会话"
  } | ConvertTo-Json)

$sessionId = $sessionResponse.session_id
Write-Host "Session ID:" $sessionId

# 保存 sessionId
$global:sessionId = $sessionId
```

**✅ 成功标志：**
```
Session ID: 123
```

### Step 5：发送对话请求（不等待上链）

```powershell
$chatResponse = Invoke-RestMethod `
  -Uri "$baseUrl/chat/completions" `
  -Method POST `
  -Headers @{
    Authorization = "Bearer $token"
  } `
  -ContentType "application/json" `
  -Body (@{
    session_id = $sessionId
    prompt = "测试异步上链是否正常，请简单回答"
    model = "zai-org/GLM-4.5"
    mode = "text"
  } | ConvertTo-Json)

$recordId = $chatResponse.record_id
Write-Host "Record ID:" $recordId
Write-Host "TX Hash (可能为null):" $chatResponse.tx_hash
Write-Host "Content:" $chatResponse.content

# 保存 recordId
$global:recordId = $recordId
```

**✅ 预期结果：**
- HTTP 200 ✅
- 内容正常返回 ✅
- `tx_hash` 可能为 `null` ✅（这是正常的，因为异步上链）
- 响应立即返回，不等待区块链确认 ✅

### Step 6：数据库验证（立即查询）

**使用 PostgreSQL 客户端或命令行：**

```sql
-- 立即查询（tx_hash 应该为 null）
SELECT 
    record_id, 
    session_id,
    role,
    content_type,
    tx_hash,
    content_hash,
    created_at
FROM generation_records
WHERE record_id = <recordId>  -- 替换为实际的 recordId
ORDER BY created_at DESC;
```

**✅ 预期：**
- `record_id` 存在 ✅
- `content` 有值 ✅
- `tx_hash` 为 `null` ✅（异步上链还未完成）
- `created_at` 是刚才的时间 ✅

### Step 7：等待 10–30 秒再次查询

```sql
-- 等待后再次查询（tx_hash 应该被补全）
SELECT 
    record_id, 
    tx_hash,
    content_hash,
    created_at
FROM generation_records
WHERE record_id = <recordId>  -- 替换为实际的 recordId
ORDER BY created_at DESC;
```

**✅ 成功标志：**
- `tx_hash` 有值（例如：`0x1234...`）✅
- 说明异步上链成功 ✅

**注意：** `generation_records` 表只有 `created_at` 字段，没有 `updated_at` 字段。如果需要查看更新时间，可以查询 `onchain_proof` 表的 `updated_at` 字段。

### Step 8：验证 OnchainProof 表

```sql
-- 查看链上证明记录
SELECT 
    id,
    generation_record_id,
    content_hash,
    tx_hash,
    status,
    contract_address,
    created_at,
    updated_at
FROM onchain_proof
WHERE generation_record_id = <recordId>  -- 替换为实际的 recordId
ORDER BY created_at DESC;
```

**✅ 预期：**
- `status` 为 `"pending"` 或 `"succeeded"` ✅
- `tx_hash` 有值 ✅
- `content_hash` 有值 ✅

---

## 四、测试 2：文档异步上链

### Step 9：上传文档

**使用 curl（Windows 10/11 自带，推荐）**

```powershell
# 使用 curl 上传文档
$response = curl.exe -X POST "$baseUrl/documents/upload" `
  -H "Authorization: Bearer $token" `
  -F "file=@test2.pdf" `
  -s

$result = $response | ConvertFrom-Json
$docId = $result.doc_id
Write-Host "Document ID:" $docId
Write-Host "File Hash:" $result.file_hash
Write-Host "TX Hash (可能为null):" $result.tx_hash
Write-Host "Status:" $result.status

# 保存 docId
$global:docId = $docId
```

```bash
curl -X POST http://localhost:8080/api/v1/documents/upload \
  -H "Authorization: Bearer <TOKEN>" \
  -F "file=@test2.pdf"
```

**✅ 预期结果：**
- HTTP 200/201 ✅
- `doc_id` 有值 ✅
- `file_hash` 立即有值（SHA-256）✅
- `tx_hash` 可能为 `null` ✅（异步上链还未完成）
- `status` 为 `"processing"` ✅

### Step 10：数据库验证（立即查询）

```sql
-- 立即查询文档记录
SELECT 
    doc_id,
    user_id,
    file_name,
    file_hash,
    tx_hash,
    status,
    upload_time
FROM documents
WHERE doc_id = <docId>  -- 替换为实际的 docId
ORDER BY upload_time DESC;
```

**✅ 预期：**
- `doc_id` 存在 ✅
- `file_hash` 有值（64位十六进制）✅
- `tx_hash` 为 `null` ✅（异步上链还未完成）

### Step 11：等待 10–30 秒再次查询

```sql
-- 等待后再次查询（tx_hash 应该被补全）
SELECT 
    doc_id,
    file_hash,
    tx_hash,
    status
FROM documents
WHERE doc_id = <docId>  -- 替换为实际的 docId
ORDER BY upload_time DESC;
```

**✅ 成功标志：**
- `tx_hash` 有值（例如：`0x1234...`）✅
- 说明文档异步上链成功 ✅

### Step 12：验证文档的 OnchainProof 记录

```sql
-- 查看文档的链上证明（注意：文档上链时 generation_record_id 为 null）
SELECT 
    id,
    generation_record_id,  -- 文档上链时这个为 null
    content_hash,
    tx_hash,
    status,
    contract_address,
    created_at,
    updated_at
FROM onchain_proof
WHERE content_hash = '0x<fileHash>'  -- 替换为实际的 file_hash（需要加 0x 前缀）
ORDER BY created_at DESC;
```

**✅ 预期：**
- `generation_record_id` 为 `null`（因为是文档上链）✅
- `content_hash` 等于文档的 `file_hash`（带 0x 前缀）✅
- `status` 为 `"pending"` 或 `"succeeded"` ✅
- `tx_hash` 有值 ✅

---

## 五、测试 3：图片生成异步上链

### Step 13：发送图片生成请求

```powershell
$imageResponse = Invoke-RestMethod `
  -Uri "$baseUrl/chat/completions" `
  -Method POST `
  -Headers @{
    Authorization = "Bearer $token"
  } `
  -ContentType "application/json" `
  -Body (@{
    session_id = $sessionId
    prompt = "一只可爱的小猫"
    model = "black-forest-labs/FLUX.1-schnell"
    mode = "image"
  } | ConvertTo-Json)

$imageRecordId = $imageResponse.record_id
Write-Host "Image Record ID:" $imageRecordId
Write-Host "Artifact URL:" $imageResponse.artifact_url
Write-Host "TX Hash (可能为null):" $imageResponse.tx_hash
Write-Host "Watermark Status:" $imageResponse.watermark_status
```

**✅ 预期结果：**
- HTTP 200 ✅
- `artifact_url` 有值（图片路径）✅
- `watermark_status` 为 `"embedded"` ✅
- `tx_hash` 可能为 `null` ✅

### Step 14：验证图片记录的异步上链

```sql
-- 查询图片生成记录
SELECT 
    record_id,
    content_type,
    artifact_url,
    tx_hash,
    content_hash,
    watermark_info,
    created_at
FROM generation_records
WHERE record_id = <imageRecordId>  -- 替换为实际的 imageRecordId
ORDER BY created_at DESC;
```

**等待 10-30 秒后再次查询，验证 `tx_hash` 是否被补全。**

---

## 六、异常场景验证（非常重要）

### 测试场景 1：RPC 连接失败

**模拟方法：**
1. 在 `application.yml` 中设置错误的 `blockchain.rpc-url`
2. 或临时断开网络

**执行测试：**
```powershell
# 发送对话请求
$chatResponse = Invoke-RestMethod `
  -Uri "$baseUrl/chat/completions" `
  -Method POST `
  -Headers @{
    Authorization = "Bearer $token"
  } `
  -ContentType "application/json" `
  -Body (@{
    session_id = $sessionId
    prompt = "测试RPC失败场景"
    model = "zai-org/GLM-4.5"
    mode = "text"
  } | ConvertTo-Json)

Write-Host "HTTP Status: 200 (应该成功)"
Write-Host "TX Hash:" $chatResponse.tx_hash
```

**✅ 预期结果：**

| 项目 | 结果 |
|------|------|
| HTTP 返回 | ✅ 成功（200） |
| 对话生成 | ✅ 成功 |
| `tx_hash` | ❌ `null`（上链失败） |
| 日志 | ✅ 有错误记录（检查后端日志） |

**验证日志：**
```bash
# 查看后端日志，应该看到类似：
# ERROR: Error submitting proof to blockchain, recordId: xxx
# ERROR: ProofService not initialized: RPC_URL or PRIVATE_KEY not configured
```

### 测试场景 2：私钥错误

**模拟方法：**
1. 在 `application.yml` 中设置错误的 `blockchain.private-key`

**执行测试：**
同上，发送对话或文档上传请求。

**✅ 预期结果：**
- HTTP 请求成功 ✅
- 业务逻辑正常 ✅
- `tx_hash` 为 `null` ✅
- 日志中有错误记录 ✅

### 测试场景 3：合约地址错误

**模拟方法：**
1. 在 `application.yml` 中设置错误的 `blockchain.contract-address`

**执行测试：**
同上。

**✅ 预期结果：**
- HTTP 请求成功 ✅
- 业务逻辑正常 ✅
- `tx_hash` 可能为 `null` 或交易失败 ✅
- 日志中有错误记录 ✅

---

## 七、完整测试检查清单

### ✅ 对话上链测试

- [ ] Step 1-3: 成功获取 Token
- [ ] Step 4: 成功创建会话
- [ ] Step 5: 对话请求立即返回（不阻塞）
- [ ] Step 6: 数据库记录立即存在，`tx_hash` 为 `null`
- [ ] Step 7: 等待后 `tx_hash` 被补全
- [ ] Step 8: `onchain_proof` 表有记录，状态正确

### ✅ 文档上链测试

- [ ] Step 9: 文档上传成功
- [ ] Step 10: 数据库记录立即存在，`file_hash` 有值，`tx_hash` 为 `null`
- [ ] Step 11: 等待后 `tx_hash` 被补全
- [ ] Step 12: `onchain_proof` 表有记录（`generation_record_id` 为 `null`）

### ✅ 图片上链测试

- [ ] Step 13: 图片生成成功，有水印
- [ ] Step 14: 等待后 `tx_hash` 被补全

### ✅ 异常场景测试

- [ ] RPC 失败：HTTP 成功，`tx_hash` 为 `null`，日志有错误
- [ ] 私钥错误：HTTP 成功，`tx_hash` 为 `null`，日志有错误
- [ ] 合约地址错误：HTTP 成功，日志有错误

---

## 八、常见问题排查

### Q1: Token 获取失败（401）

**原因：**
- nonce 过期（需要重新获取）
- 签名错误（需要重新签名）
- 钱包地址不匹配

**解决：**
1. 重新执行 Step 1-3
2. 确保 MetaMask 签名时使用的是正确的钱包地址

### Q2: 对话/文档请求返回 401

**原因：**
- Token 过期
- Authorization header 格式错误

**解决：**
```powershell
# 检查 token 是否正确
Write-Host "Token:" $token

# 确保 header 格式正确
Authorization: Bearer <token>
```

### Q3: `tx_hash` 一直为 `null`

**可能原因：**
1. RPC 配置错误
2. 私钥错误
3. 合约地址错误
4. 网络问题

**排查步骤：**
1. 检查后端日志
2. 检查 `application.yml` 配置
3. 检查 `onchain_proof` 表的 `status` 字段

### Q4: 数据库连接失败

**解决：**
1. 检查 PostgreSQL 服务是否启动
2. 检查 `application.yml` 中的数据库配置
3. 检查网络连接

---

## 九、性能验证

### 测试并发请求

```powershell
# 同时发送多个对话请求
1..5 | ForEach-Object {
    Start-Job -ScriptBlock {
        $baseUrl = "http://localhost:8080/api/v1"
        $token = "<YOUR_TOKEN>"
        $sessionId = <YOUR_SESSION_ID>
        
        Invoke-RestMethod `
          -Uri "$baseUrl/chat/completions" `
          -Method POST `
          -Headers @{ Authorization = "Bearer $token" } `
          -ContentType "application/json" `
          -Body (@{
            session_id = $sessionId
            prompt = "并发测试 $_"
            model = "zai-org/GLM-4.5"
            mode = "text"
          } | ConvertTo-Json)
    }
}

# 等待所有任务完成
Get-Job | Wait-Job | Receive-Job
```

**✅ 预期：**
- 所有请求都立即返回（不等待上链）✅
- 响应时间 < 5 秒（取决于 LLM API）✅
- 后续 `tx_hash` 都能被补全 ✅

---
