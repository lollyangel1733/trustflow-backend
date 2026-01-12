-- 创建链上证明表
-- 用于存储生成内容的哈希值、交易哈希和上链状态
CREATE TABLE IF NOT EXISTS onchain_proof (
  id SERIAL PRIMARY KEY,
  generation_record_id BIGINT NULL,  -- 关联生成记录ID，可为NULL
  content_hash VARCHAR(66) NOT NULL,  -- 内容哈希值 (0x + 64 hex)
  tx_hash VARCHAR(66),                -- 链上交易哈希
  contract_address VARCHAR(42),       -- 合约地址
  status VARCHAR(20) DEFAULT 'pending', -- 状态: pending, succeeded, failed
  created_at TIMESTAMPTZ DEFAULT NOW(),
  updated_at TIMESTAMPTZ DEFAULT NOW()
);

-- 创建索引以加速查询
CREATE INDEX IF NOT EXISTS idx_onchain_proof_tx_hash ON onchain_proof(tx_hash);
CREATE INDEX IF NOT EXISTS idx_onchain_proof_generation_record_id ON onchain_proof(generation_record_id);
CREATE INDEX IF NOT EXISTS idx_onchain_proof_content_hash ON onchain_proof(content_hash);
CREATE INDEX IF NOT EXISTS idx_onchain_proof_status ON onchain_proof(status);

-- 添加注释
COMMENT ON TABLE onchain_proof IS '链上存证记录表，存储生成内容的哈希值和区块链交易信息';
COMMENT ON COLUMN onchain_proof.generation_record_id IS '关联的生成记录ID';
COMMENT ON COLUMN onchain_proof.content_hash IS '生成内容的keccak256哈希值（0x开头）';
COMMENT ON COLUMN onchain_proof.tx_hash IS '区块链交易哈希';
COMMENT ON COLUMN onchain_proof.contract_address IS '智能合约地址';
COMMENT ON COLUMN onchain_proof.status IS '上链状态：pending(待处理), succeeded(成功), failed(失败)';







