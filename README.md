# 平台介绍

## 🏠【关于我们】

![天天开源](https://open.tntlinking.com/assets/logo-b-BzFUYaRU.png) 

天天开源致⼒于打造中国应⽤管理软件开源⽣态，⾯向医疗、企业、教育三⼤⾏业信息化需求，提供优质的开源软件产品与解决⽅案。平台现已发布OpenHIS、OpenCOM、OpenEDU系列开源产品，并持续招募⽣态合作伙伴，期待共同构建开源创新的⾏业协作模式，加速⾏业的数字化进程。

天天开源的前⾝是新致开源，最早于2022年6⽉发布开源医疗软件平台OpenHIS.org.cn，于2023年6⽉发布开源企业软件平台OpenCOM.com.cn。2025年7⽉，新致开源品牌更新为天天开源，我们始终秉持开源、专业、协作的理念，致⼒于为医疗、教育、中⼩企业等⾏业提供优质的开源解决⽅案。

了解我们：https://open.tntlinking.com/about?site=gitee

## 💾【部署包下载】

请访问官网产品中心下载部署包：https://open.tntlinking.com/resource/productCenter?site=gitee

## 📚【支持文档】

技术支持资源：https://open.tntlinking.com/resource/technicalSupport?site=gitee
（含演示环境、操作手册、部署手册、开发手册、常见问题等）

产品介绍：https://open.tntlinking.com/resource/industryKnowledge?site=gitee

操作教程：https://open.tntlinking.com/resource/operationTutorial?site=gitee

沙龙回顾：https://open.tntlinking.com/resource/openSourceSalon#23?site=gitee

## 🤝【合作方式】

产品服务价格：https://open.tntlinking.com/cost?site=gitee

加入生态伙伴：https://open.tntlinking.com/ecology/becomePartner?site=gitee

## 🤗【技术社区】

请访问官网扫码加入技术社区交流：https://open.tntlinking.com/ecology/joinCommunity?site=gitee

请关注公众号【天天开源软件】以便获得最新产品更新信息。



# 项目介绍
OPENEDU智能排课系统是一款广泛适用于小学、初中、高中、中职和教培机构的智能排课系统。系统提供动态课表、请假调换课、教师课时量统计分析等核心功能，并具备可视化拖拽调课、智能调课提示、冲突自动预警等特色，帮助教务人员以更少的操作，获得更快捷、更合理的排课结果。

系统集成六大核心模块，涵盖排课任务管理、基础信息配置、智能规则设定、自动排课引擎、课表灵活调整、多维度课表查询与发布。系统支持班级、教师、课程、教室等多维度排课约束，可自动规避时间冲突，并允许手动微调，确保课表科学合理。支持学期排课复制、合班管理、预排课、教师/班级专属时间限制等特色功能，适配公立学校、私立院校及培训机构等多种教育场景，满足不同规模学校的排课需求。

如需要其他产品源码，可访问天天开源官网。

---

## 社区优化版说明（openedu-ics-optimized）

本仓库基于天天开源 OpenEDU 智能排课系统（上游：`openedu-ics-master`，基于若依 3.8.8）进行缺陷修复与工程优化，遵循上游 **GPL-3.0** 许可证开源，完整保留原 `LICENSE` 与版权声明，业务功能与数据库结构保持兼容。

### 本次优化内容

| 类别 | 说明 |
|---|---|
| 算法正确性 | 修复 `GeneticAlgorithm.crossover()` 返回原染色体导致交叉算子失效；未收敛到 0 冲突时返回历史最优解而非空列表；精英数按实际种群规模取值，避免越界 |
| 数值健壮性 | 修复任务初始化中的除零/负值与 int 位移溢出风险；`getSchedulePlanHours()` 预排课分支先扣减课时再清零 `twoHours`；移除空 catch 吞异常 |
| 数据一致性 | 核心写操作补 `@Transactional(rollbackFor = Exception.class)`，覆盖任务更新与排课启动等多表写入场景 |
| 性能 | 遗传算法配置查询由线性 stream 改为 Map 索引；移除排课主流程中的控制台调试打印与无用调试方法 |
| 工程规范 | 4 个实验性/测试类从 `src/main/java` 移至 `src/test/java`；敏感配置（数据库、Druid 控制台、JWT 密钥、上传路径、日志级别）支持环境变量覆盖；修正 `开发文档.md` 中 node 版本与 `npm run dev` 命令、Maven 镜像 HTTPS |

### 部署环境变量（可选，均有本地开发默认值）

参考 `.env.example`：

- `DB_USERNAME` / `DB_PASSWORD`：数据库连接账号密码
- `DRUID_USERNAME` / `DRUID_PASSWORD`：Druid 监控台账号密码
- `JWT_SECRET`：令牌签名密钥（**生产环境务必覆盖**）
- `RUOYI_PROFILE`：文件上传根目录
- `LOG_LEVEL`：业务日志级别

### 启动方式

1. 导入 `sql/ry_20240629.sql`、`sql/quartz.sql`、`sql/teach_comm.sql`、`sql/teach_paike_dump.sql`（及必要的增量脚本）
2. 配置 `ruoyi-admin/src/main/resources/application-druid.yml` 数据库与 Redis
3. 后端：`mvn spring-boot:run`（或 IDEA 启动 `RuoYiApplication`）
4. 前端：`cd ruoyi-ui && npm install && npm run dev`

详细环境安装见 `开发文档.md`。

