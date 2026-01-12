# BE-4 端到端测试脚本
# 用途：测试从登录到上链的完整流程

$baseUrl = "http://localhost:8080"
$walletAddress = "0x373f714b2fad387c1aac6f2ee4ed8ba9770fc703"

Write-Host "=== BE-4 端到端测试 ===" -ForegroundColor Green
Write-Host ""

# 步骤 1: 获取 nonce
Write-Host "[1/5] 获取 nonce..." -ForegroundColor Yellow
$nonceResponse = Invoke-RestMethod -Uri "$baseUrl/auth/nonce" `
    -Method POST `
    -ContentType "application/json" `
    -Body (@{
        wallet_address = $walletAddress
    } | ConvertTo-Json)

$nonce = $nonceResponse.nonce
Write-Host "✓ Nonce: $nonce" -ForegroundColor Green
Write-Host ""

# 步骤 2: 提示用户使用 MetaMask 签名
Write-Host "[2/5] 请使用 MetaMask 签名以下消息：" -ForegroundColor Yellow
Write-Host "消息: $nonce" -ForegroundColor Cyan
Write-Host ""
$signature = Read-Host "请输入签名结果 (0x...)"

if (-not $signature -or -not $signature.StartsWith("0x")) {
    Write-Host "❌ 签名格式错误，应以 0x 开头" -ForegroundColor Red
    exit 1
}

# 步骤 3: 登录获取 token
Write-Host "[3/5] 登录获取 token..." -ForegroundColor Yellow
try {
    $loginResponse = Invoke-RestMethod -Uri "$baseUrl/auth/login" `
        -Method POST `
        -ContentType "application/json" `
        -Body (@{
            wallet_address = $walletAddress
            signature = $signature
            nonce = $nonce
        } | ConvertTo-Json)
    
    $token = $loginResponse.access_token
    Write-Host "✓ Token 获取成功" -ForegroundColor Green
    Write-Host "Token: $($token.Substring(0, [Math]::Min(50, $token.Length)))..." -ForegroundColor Gray
    Write-Host ""
} catch {
    Write-Host "❌ 登录失败: $($_.Exception.Message)" -ForegroundColor Red
    if ($_.ErrorDetails.Message) {
        Write-Host "错误详情: $($_.ErrorDetails.Message)" -ForegroundColor Red
    }
    exit 1
}

# 步骤 4: 创建会话
Write-Host "[4/5] 创建会话..." -ForegroundColor Yellow
try {
    $sessionResponse = Invoke-RestMethod -Uri "$baseUrl/sessions" `
        -Method POST `
        -ContentType "application/json" `
        -Headers @{
            Authorization = "Bearer $token"
        } `
        -Body (@{
            title = "BE-4 测试会话"
        } | ConvertTo-Json)
    
    $sessionId = $sessionResponse.session_id
    Write-Host "✓ 会话创建成功" -ForegroundColor Green
    Write-Host "Session ID: $sessionId" -ForegroundColor Cyan
    Write-Host ""
} catch {
    Write-Host "❌ 创建会话失败: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}

# 步骤 5: 发送对话请求（触发上链）
Write-Host "[5/5] 发送对话请求（触发上链）..." -ForegroundColor Yellow
try {
    $chatResponse = Invoke-RestMethod -Uri "$baseUrl/chat/completions" `
        -Method POST `
        -ContentType "application/json" `
        -Headers @{
            Authorization = "Bearer $token"
        } `
        -Body (@{
            session_id = $sessionId
            prompt = "这是 BE-4 演示生成内容，用于验证异步上链功能"
            model = "gpt-4"
            mode = "text"
        } | ConvertTo-Json)
    
    Write-Host "✓ 对话请求成功" -ForegroundColor Green
    Write-Host ""
    Write-Host "响应信息:" -ForegroundColor Cyan
    Write-Host "  Record ID: $($chatResponse.record_id)" -ForegroundColor Gray
    Write-Host "  Content: $($chatResponse.content)" -ForegroundColor Gray
    Write-Host "  TX Hash: $($chatResponse.tx_hash)" -ForegroundColor Gray
    Write-Host ""
    Write-Host "⚠️  注意: tx_hash 可能为 null（异步上链需要时间）" -ForegroundColor Yellow
    Write-Host ""
    Write-Host "=== 下一步验证 ===" -ForegroundColor Green
    Write-Host "1. 等待 10-30 秒后，查询数据库:" -ForegroundColor Cyan
    Write-Host "   SELECT * FROM onchain_proof ORDER BY created_at DESC LIMIT 5;" -ForegroundColor Gray
    Write-Host ""
    Write-Host "2. 查询生成记录:" -ForegroundColor Cyan
    Write-Host "   SELECT record_id, tx_hash, content FROM generation_records WHERE record_id = $($chatResponse.record_id);" -ForegroundColor Gray
    Write-Host ""
    Write-Host "3. 如果 tx_hash 已生成，在 Etherscan 查看:" -ForegroundColor Cyan
    Write-Host "   https://sepolia.etherscan.io/tx/<TX_HASH>" -ForegroundColor Gray
    Write-Host ""
    Write-Host "4. 使用验证接口:" -ForegroundColor Cyan
    Write-Host "   curl http://localhost:8080/verify/tx/<TX_HASH>" -ForegroundColor Gray
    Write-Host ""
    
} catch {
    Write-Host "❌ 对话请求失败: $($_.Exception.Message)" -ForegroundColor Red
    if ($_.ErrorDetails.Message) {
        Write-Host "错误详情: $($_.ErrorDetails.Message)" -ForegroundColor Red
    }
    Write-Host ""
    Write-Host "常见问题:" -ForegroundColor Yellow
    Write-Host "1. 检查 Authorization header 是否正确" -ForegroundColor Gray
    Write-Host "2. 检查 session_id 是否存在" -ForegroundColor Gray
    Write-Host "3. 检查请求体格式是否正确（不应包含 user 字段）" -ForegroundColor Gray
    exit 1
}

Write-Host "=== 测试完成 ===" -ForegroundColor Green


