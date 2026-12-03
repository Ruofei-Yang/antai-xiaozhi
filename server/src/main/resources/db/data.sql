-- ============================================================
-- 安泰小智 · 种子数据（在 schema.sql 之后执行）
-- ============================================================
USE antai_xiaozhi;

INSERT INTO member (openid, name, role, phone, slogan) VALUES
  ('mock_1', '张三', 'manager', '13800000001', '门店房源，一条不落'),
  ('mock_2', '李四', 'agent',   '13800000002', '专业带看')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO community (district, area, name) VALUES
  ('红桥区', '邵公庄', '仁爱花园'),
  ('红桥区', '邵公庄', '跃进里'),
  ('和平区', '体育馆', '君隆广场'),
  ('东丽区', '空港经济区', '远洋新干线')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO listing
  (crm_no, deal_type, property_type, status, community_id, building, unit, room_no,
   floor, floor_total, rooms, halls, baths, balconies, area, orientation, decoration,
   property_nature, sale_price, unit_price, rent_price, remark, source_platform,
   dedupe_key, created_by)
VALUES
  ('FY-19-1123', '出售', '住宅', '公盘',
   (SELECT id FROM community WHERE name = '仁爱花园'),
   '55号', '2单元', '903', 9, 10, 1, 1, 1, 1, 46.50, '南北', '精装', '商品房',
   118.00, 25376, NULL, '满五唯一', '贝壳', '仁爱花园|55号|2单元|903', 2),
  ('FY-19-1101', '出售', '住宅', '待确认',
   (SELECT id FROM community WHERE name = '君隆广场'),
   '11号楼', '1单元', '1101', 11, 32, 1, 1, 1, 1, 43.00, '南', '简装', '商品房',
   96.00, 22325, NULL, '业主急售', '58', '君隆广场|11号楼|1单元|1101', 2),
  ('FY-19-1008', '出售', '别墅', '淘宝池',
   (SELECT id FROM community WHERE name = '远洋新干线'),
   '1', '1', '111', 1, 1, 3, 2, 2, 1, 150.00, '南北', '精装', '商品房',
   320.00, 21333, NULL, NULL, '安居客', '远洋新干线|1|1|111', 1)
ON DUPLICATE KEY UPDATE status = VALUES(status);

INSERT INTO tag (name, color) VALUES
  ('独', '#2563EB'), ('钥', '#1D4ED8'), ('海', '#1F7A4D'), ('图', '#4B5563')
ON DUPLICATE KEY UPDATE color = VALUES(color);

INSERT IGNORE INTO listing_tag (listing_id, tag_id)
SELECT l.id, t.id FROM listing l JOIN tag t ON t.name = '图' WHERE l.crm_no = 'FY-19-1123';

INSERT IGNORE INTO listing_tag (listing_id, tag_id)
SELECT l.id, t.id FROM listing l JOIN tag t ON t.name = '钥' WHERE l.crm_no = 'FY-19-1008';

INSERT INTO listing_visit (listing_id, member_id, visit_date, customer_count, note)
SELECT l.id, 1, '2026-11-20', 2, '客户一家三口'
FROM listing l WHERE l.crm_no = 'FY-19-1123';

INSERT INTO listing_review (listing_id, member_id, type, content)
SELECT l.id, 2, '客户反馈', '客户反馈朝北介意'
FROM listing l WHERE l.crm_no = 'FY-19-1123';
