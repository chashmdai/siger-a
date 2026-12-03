-- SIGER 0.9.2 (gate B04; D48): indice de inbox_notice por recurso. Aditiva y portable (H2 MODE=MySQL y MySQL 8.4), sin
-- CHECK. Medido en MySQL 8.4 con 50.005 COM y 249.925 avisos (NoticeIndexMeasureTest): sin el, las dos consultas de
-- DistributionNotices (COM del Formulario por distribuir sin aviso y el conteo por COM) recorren inbox_notice completa.
CREATE INDEX ix_notice_resource ON inbox_notice(resource_type,resource_id);
