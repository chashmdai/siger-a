ALTER TABLE requirement ADD COLUMN attention_authority_flow_id BIGINT;
ALTER TABLE requirement ADD CONSTRAINT fk_attention_authority_flow FOREIGN KEY(attention_authority_flow_id) REFERENCES flow_request(id);
CREATE INDEX ix_flow_req_kind_state ON flow_request(requirement_id,kind,state,id);
