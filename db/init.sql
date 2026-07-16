-- 一键创建数据库和所有表
CREATE DATABASE IF NOT EXISTS login_demo
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE login_demo;

CREATE TABLE IF NOT EXISTS user (
                                    id       INT AUTO_INCREMENT PRIMARY KEY,
                                    username VARCHAR(100) NOT NULL,
    password VARCHAR(100) NOT NULL
    );

CREATE TABLE IF NOT EXISTS resume (
                                      id                 INT AUTO_INCREMENT PRIMARY KEY,
                                      userId             INT,
                                      name               VARCHAR(100),
    age                INT,
    sex                VARCHAR(10),
    phone              VARCHAR(50),
    email              VARCHAR(100),
    address            VARCHAR(255),
    education          VARCHAR(100),
    school             VARCHAR(100),
    workExperience     TEXT,
    projectExperience  TEXT,
    skill              TEXT,
    hobby              TEXT,
    createdAt          DATETIME,
    updatedAt          DATETIME
    );
