-- ============================================================
-- 安泰小智 · 唯一一份表结构（MySQL 5.7+）
-- 用法：mysql -uroot -p < server/src/main/resources/db/schema.sql
-- 执行顺序：schema.sql → data.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS antai_xiaozhi
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE antai_xiaozhi;

-- 先删子表，再删父表（有外键）
DROP TABLE IF EXISTS listing_review;
DROP TABLE IF EXISTS listing_visit;
DROP TABLE IF EXISTS listing_tag;
DROP TABLE IF EXISTS listing;
DROP TABLE IF EXISTS community;
DROP TABLE IF EXISTS tag;
DROP TABLE IF EXISTS intake_task;
DROP TABLE IF EXISTS member;

-- ------------------------------------------------------------
-- 门店成员（登录）
-- ------------------------------------------------------------
CREATE TABLE member (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  openid      VARCHAR(64)  NOT NULL COMMENT '微信 openid，一人一个',
  name        VARCHAR(20)  NOT NULL COMMENT '姓名',
  role        VARCHAR(16)  NOT NULL DEFAULT 'agent' COMMENT 'agent / manager',
  phone       VARCHAR(20)           DEFAULT NULL,
  avatar_url  VARCHAR(255)          DEFAULT NULL,
  slogan      VARCHAR(50)           DEFAULT NULL,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_openid (openid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门店成员';

-- ------------------------------------------------------------
-- 小区字典：区 / 片区 / 小区
-- ------------------------------------------------------------
CREATE TABLE community (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  district    VARCHAR(20)  NOT NULL COMMENT '区，如 红桥区',
  area        VARCHAR(20)  NOT NULL DEFAULT '' COMMENT '片区',
  name        VARCHAR(60)  NOT NULL COMMENT '小区名',
  alias       VARCHAR(120)          DEFAULT NULL,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_community (district, area, name),
  KEY idx_community_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='小区字典';

-- ------------------------------------------------------------
-- 房源主表
-- ------------------------------------------------------------
CREATE TABLE listing (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  crm_no          VARCHAR(32)      DEFAULT NULL COMMENT 'CRM 房源编号',
  deal_type       VARCHAR(8)  NOT NULL DEFAULT '出售' COMMENT '出售 / 出租',
  property_type   VARCHAR(16) NOT NULL DEFAULT '住宅',
  status          VARCHAR(16) NOT NULL DEFAULT '待确认'
                  COMMENT '私盘/公盘/待确认/淘宝池/已售/暂不推荐',

  community_id    BIGINT UNSIGNED NOT NULL,
  building        VARCHAR(16)      DEFAULT NULL,
  unit            VARCHAR(16)      DEFAULT NULL,
  room_no         VARCHAR(16)      DEFAULT NULL,
  floor           INT              DEFAULT NULL,
  floor_total     INT              DEFAULT NULL,

  rooms           INT              DEFAULT NULL,
  halls           INT              DEFAULT NULL,
  baths           INT              DEFAULT NULL,
  balconies       INT              DEFAULT NULL,
  area            DECIMAL(8,2)     DEFAULT NULL COMMENT '建筑面积 ㎡',
  orientation     VARCHAR(16)      DEFAULT NULL,
  decoration      VARCHAR(16)      DEFAULT NULL,
  property_nature VARCHAR(16)      DEFAULT NULL,

  sale_price      DECIMAL(12,2)    DEFAULT NULL COMMENT '售价（万元）',
  rent_price      DECIMAL(10,2)    DEFAULT NULL COMMENT '租价（元/月）',
  unit_price      INT              DEFAULT NULL COMMENT '单价（元/㎡）',

  remark          VARCHAR(500)     DEFAULT NULL,
  source_platform VARCHAR(20)      DEFAULT NULL,
  source_url      VARCHAR(500)     DEFAULT NULL,
  source_text     MEDIUMTEXT                COMMENT '粘贴的原始文本',
  dedupe_key      VARCHAR(180)     DEFAULT NULL COMMENT '小区|座栋|单元|房号',

  created_by      BIGINT UNSIGNED  DEFAULT NULL,
  updated_by      BIGINT UNSIGNED  DEFAULT NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted_at      DATETIME         DEFAULT NULL,
  -- 软删后 crm_no / dedupe_key 原值保留，但“有效值”变 NULL：
  -- 这样历史编号还能查，新的同编号/同房号房源又能重新录入。
  active_crm_no   VARCHAR(32)  GENERATED ALWAYS AS (IF(deleted_at IS NULL, crm_no, NULL)) STORED,
  active_dedupe_key VARCHAR(180) GENERATED ALWAYS AS (IF(deleted_at IS NULL, dedupe_key, NULL)) STORED,

  PRIMARY KEY (id),
  UNIQUE KEY uk_crm_no (active_crm_no),
  UNIQUE KEY uk_dedupe (active_dedupe_key),
  KEY idx_crm_no (crm_no),
  KEY idx_dedupe_key (dedupe_key),
  KEY idx_status (status, updated_at),
  KEY idx_community (community_id),
  KEY idx_area (area),
  CONSTRAINT fk_listing_community FOREIGN KEY (community_id) REFERENCES community (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房源主表';

CREATE TABLE tag (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name       VARCHAR(12)  NOT NULL,
  color      VARCHAR(16)  NOT NULL DEFAULT '',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='标签字典';

CREATE TABLE listing_tag (
  listing_id BIGINT UNSIGNED NOT NULL,
  tag_id     BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (listing_id, tag_id),
  KEY idx_tag (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='房源-标签';

CREATE TABLE listing_visit (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  listing_id     BIGINT UNSIGNED NOT NULL,
  member_id      BIGINT UNSIGNED NOT NULL,
  visit_date     DATE            NOT NULL,
  customer_count INT             NOT NULL DEFAULT 1,
  note           VARCHAR(200)    DEFAULT NULL,
  created_at     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_listing_date (listing_id, visit_date),
  KEY idx_member_date (member_id, visit_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='带看记录';

CREATE TABLE listing_review (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  listing_id BIGINT UNSIGNED NOT NULL,
  member_id  BIGINT UNSIGNED NOT NULL,
  type       VARCHAR(12) NOT NULL DEFAULT '评价',
  content    VARCHAR(500) NOT NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_listing (listing_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评价与客户反馈';

-- ------------------------------------------------------------
-- 解析任务（AI 产物先落草稿，人工确认后才进 listing）
-- ------------------------------------------------------------
CREATE TABLE intake_task (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  task_id       VARCHAR(64)  NOT NULL COMMENT '返回给前端的任务号',
  req_id        VARCHAR(64)  DEFAULT NULL COMMENT '客户端幂等号',
  member_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '经纪人id',
  input_type    VARCHAR(12)  NOT NULL DEFAULT 'text' COMMENT 'text/image/audio/link/agent',
  raw_text      MEDIUMTEXT            COMMENT '原始文本，可回溯',
  image_urls    JSON                  COMMENT '截图地址数组',
  model         VARCHAR(40)  DEFAULT NULL,
  prompt_version VARCHAR(12) DEFAULT NULL,
  status        VARCHAR(16)  NOT NULL DEFAULT 'done'
                COMMENT 'done/partial/failed/confirmed/cancelled',
  parsed_json   JSON                  COMMENT '完整 IntakeResult',
  error_msg     VARCHAR(500) DEFAULT NULL,
  listing_id    BIGINT UNSIGNED DEFAULT NULL,
  confirmed_at  DATETIME     DEFAULT NULL,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_id (task_id),
  KEY idx_req_id (req_id),
  KEY idx_member_req (member_id, req_id),
  KEY idx_member_time (member_id, created_at),
  KEY idx_status_time (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='解析任务/草稿';