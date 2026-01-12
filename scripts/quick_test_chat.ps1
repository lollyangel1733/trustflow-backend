# 快速测试脚本（如果已有 token）
# 用法: .\scripts\quick_test_chat.ps1 -Token "YOUR_TOKEN" -SessionId 1

param(
    [Parameter(Mandatory=$true)]
    [string]$Token,
    
    [Parameter(Mandatory=$true)]
    [int]$SessionId,
    
    [string]$Prompt = "这是 BE-4 演示生成内容，用于验证异步上链功能"
)

$baseUrl = "http://localhost:8080"

Write-Host "=== 快速测试对话请求 ===" -ForegroundColor Green
Write-Host ""

try {
    $body = @{
        session_id = $SessionId
        prompt = $Prompt
        model = "gpt-4"
        mode = "text"
    } | ConvertTo-Json
    
    Write-Host "请求体:" -ForegroundColor Yellow
    Write-Host $body -ForegroundColor Gray
    Write-Host ""
    
    $response = Invoke-RestMethod -Uri "$baseUrl/chat/completions" `
        -Method POST `
        -ContentType "application/json" `
        -Headers @{
            Authorization = "Bearer $Token"
        } `
        -Body $body
    
    Write-Host "✓ 请求成功" -ForegroundColor Green
    Write-Host ""
    Write-Host "响应:" -ForegroundColor Cyan
    $response | ConvertTo-Json -Depth 10 | Write-Host
    
    Write-Host ""
    Write-Host "⚠️  注意: tx_hash 可能为 null（异步上链需要时间）" -ForegroundColor Yellow
    Write-Host "等待 10-30 秒后查询数据库验证上链结果" -ForegroundColor Yellow
    
} catch {
    Write-Host "❌ 请求失败: $($_.Exception.Message)" -ForegroundColor Red
    if ($_.ErrorDetails.Message) {
        Write-Host "错误详情: $($_.ErrorDetails.Message)" -ForegroundColor Red
    }
    Write-Host ""
    Write-Host "检查点:" -ForegroundColor Yellow
    Write-Host "1. Token 是否有效" -ForegroundColor Gray
    Write-Host "2. Session ID 是否存在" -ForegroundColor Gray
    Write-Host "3. 请求体格式是否正确（不应包含 user 字段）" -ForegroundColor Gray
}


