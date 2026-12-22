-- 危险：下面的 USE travel 会切换目标库，随后清空全部 10 张业务表（含用户、收藏和计划）。
-- 常规初始化请跳过本脚本。仅限已备份、可丢弃的独立本地演示环境。
-- 不创建账号；收藏和旅游计划留空，待用户自行注册后创建。
-- 开放时间以官方公告为准；游玩时长和浏览量仅供演示。
USE travel;
SET NAMES utf8mb4;
START TRANSACTION;
DELETE FROM plan_item;
DELETE FROM plan_day;
DELETE FROM travel_plan;
DELETE FROM favorite;
DELETE FROM scenic_spot_tag;
DELETE FROM scenic_spot_category;
DELETE FROM scenic_tag;
DELETE FROM scenic_category;
DELETE FROM scenic_spot;
DELETE FROM app_user;

INSERT INTO scenic_category (id,name,description) VALUES
(1,'历史文化','古迹、园林和传统文化'),(2,'自然风光','山水与湖泊'),(3,'城市地标','城市建筑与公共空间');
INSERT INTO scenic_tag (id,name,description) VALUES
(1,'亲子','家庭出游'),(2,'拍照','摄影打卡'),(3,'轻松','休闲漫步'),(4,'历史','历史文化'),(5,'夜景','夜间观景');
INSERT INTO scenic_spot (id,name,city,description,address,detail,opening_hours,suggested_minutes,view_count) VALUES
(1,'故宫博物院','北京','明清宫殿建筑群与博物馆','北京市东城区景山前街4号','沿中轴线参观宫殿与院落，建议提前预约。','以官方预约公告为准',240,1286),
(2,'天坛公园','北京','祭天建筑与古树园林','北京市东城区天坛东里甲1号','可结合祈年殿、皇穹宇与圜丘安排半日游。','以官方公告为准',150,813),
(3,'颐和园','北京','昆明湖畔的皇家园林','北京市海淀区新建宫门路19号','沿长廊和昆明湖游览，建议预留半天。','以官方公告为准',240,974),
(4,'北海公园','北京','湖泊与古典园林相结合的城市公园','北京市西城区文津街1号','适合湖畔散步与园林摄影。','以官方公告为准',120,562),
(5,'景山公园','北京','俯瞰北京中轴线的登高地点','北京市西城区景山西街44号','可与故宫安排在同一天，登高需步行台阶。','以官方公告为准',60,632),
(6,'奥林匹克公园','北京','奥运场馆与城市公共空间','北京市朝阳区北辰东路','适合步行观景和拍摄场馆外观。','各区域以官方公告为准',120,721),
(7,'西湖','杭州','山水与人文交融的湖泊景区','浙江省杭州市西湖区','适合按体力选择湖畔漫步、骑行或游船。','公共开放区域以现场公告为准',300,1560),
(8,'灵隐寺','杭州','山林中的历史寺院','浙江省杭州市西湖区法云弄1号','可结合飞来峰游览，注意预约与购票要求。','以官方公告为准',180,1022),
(9,'外滩','上海','黄浦江沿岸建筑与江景步道','上海市黄浦区中山东一路','适合傍晚沿江步行，欣赏两岸建筑。','公共开放区域以现场公告为准',90,1890),
(10,'拙政园','苏州','江南古典园林代表','江苏省苏州市姑苏区东北街178号','以水景、亭台和庭院构成丰富的园林空间。','以官方公告为准',150,688),
(11,'平江路历史街区','苏州','江南水巷与传统街巷','江苏省苏州市姑苏区平江路','适合沿河散步，体验茶馆与传统街区。','商户营业时间各异',120,542),
(12,'鼓浪屿','厦门','海岛风光与近代建筑街区','福建省厦门市思明区鼓浪屿','需乘船上岛，建议提前安排船票和步行路线。','船班与景点以官方公告为准',360,1325);
INSERT INTO scenic_spot_category VALUES
(1,1),(2,1),(3,1),(4,2),(5,2),(6,3),(7,2),(8,1),(9,3),(10,1),(11,1),(12,2);
INSERT INTO scenic_spot_tag VALUES
(1,2),(1,4),(2,1),(2,4),(3,2),(3,4),(4,3),(5,2),(6,1),(6,5),(7,2),(7,3),(8,4),(9,2),(9,5),(10,2),(10,4),(11,3),(11,5),(12,2),(12,3);
-- 补充多个城市的景点，便于搜索、分页和 AI 行程演示。
INSERT INTO scenic_spot (id,name,city,description,detail,opening_hours,suggested_minutes,view_count) VALUES
(13,'西溪国家湿地公园','杭州','自然湿地与水乡景观','自然湿地与水乡景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,100),
(14,'雷峰塔','杭州','西湖南岸的文化地标','西湖南岸的文化地标。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,117),
(15,'京杭大运河杭州段','杭州','运河沿岸历史街区','运河沿岸历史街区。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,134),
(16,'浙江省博物馆','杭州','地域历史与文化展览','地域历史与文化展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,151),
(17,'豫园','上海','江南古典园林','江南古典园林。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,168),
(18,'上海博物馆','上海','中国古代艺术与历史展览','中国古代艺术与历史展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,185),
(19,'东方明珠广播电视塔','上海','陆家嘴城市地标','陆家嘴城市地标。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,202),
(20,'世纪公园','上海','城市绿地与湖景','城市绿地与湖景。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,219),
(21,'留园','苏州','古典园林与庭院景观','古典园林与庭院景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,236),
(22,'虎丘','苏州','古塔与山林景观','古塔与山林景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,253),
(23,'苏州博物馆','苏州','历史文物与建筑空间','历史文物与建筑空间。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,270),
(24,'金鸡湖','苏州','城市湖滨休闲空间','城市湖滨休闲空间。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,287),
(25,'厦门园林植物园','厦门','植物专类园与山地景观','植物专类园与山地景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,304),
(26,'环岛路','厦门','海岸步道与沙滩景观','海岸步道与沙滩景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,321),
(27,'南普陀寺','厦门','山海之间的历史寺院','山海之间的历史寺院。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,338),
(28,'集美学村','厦门','校园建筑与人文街区','校园建筑与人文街区。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,355),
(29,'成都大熊猫繁育研究基地','成都','大熊猫保护与科普展示','大熊猫保护与科普展示。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,372),
(30,'武侯祠','成都','三国历史文化纪念地','三国历史文化纪念地。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,389),
(31,'杜甫草堂','成都','诗歌文化与园林景观','诗歌文化与园林景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,406),
(32,'宽窄巷子','成都','传统院落与城市街区','传统院落与城市街区。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,423),
(33,'成都博物馆','成都','成都历史与城市文化展览','成都历史与城市文化展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,440),
(34,'人民公园','成都','茶馆文化与城市休闲','茶馆文化与城市休闲。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,457),
(35,'秦始皇帝陵博物院','西安','秦代陵园与兵马俑遗址','秦代陵园与兵马俑遗址。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,474),
(36,'西安城墙','西安','古城防御建筑与步道','古城防御建筑与步道。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,491),
(37,'大雁塔','西安','古塔与佛教文化地标','古塔与佛教文化地标。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,508),
(38,'陕西历史博物馆','西安','陕西历史文物展览','陕西历史文物展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,525),
(39,'大唐芙蓉园','西安','唐文化主题园林','唐文化主题园林。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,542),
(40,'大唐不夜城','西安','唐文化主题步行街区','唐文化主题步行街区。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,559),
(41,'南京博物院','南京','历史文物与艺术展览','历史文物与艺术展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,576),
(42,'中山陵','南京','近代历史纪念建筑','近代历史纪念建筑。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,593),
(43,'玄武湖','南京','城市湖泊与园林','城市湖泊与园林。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',180,610),
(44,'夫子庙秦淮风光带','南京','传统街区与河岸景观','传统街区与河岸景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,627),
(45,'明孝陵','南京','明代陵寝与山林景观','明代陵寝与山林景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,644),
(46,'老门东','南京','传统民居与街巷','传统民居与街巷。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,661),
(47,'中国国家博物馆','北京','历史与文化综合展览','历史与文化综合展览。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,678),
(48,'什刹海','北京','湖泊与胡同街区','湖泊与胡同街区。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,695),
(49,'八达岭长城','北京','长城建筑与山地景观','长城建筑与山地景观。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,712),
(50,'雍和宫','北京','历史建筑与宗教文化','历史建筑与宗教文化。可结合周边景点安排游览，具体预约与交通信息请出行前确认。','以官方公告为准',120,729);
INSERT INTO scenic_spot_category (scenic_spot_id,category_id) VALUES
(13,2),(14,1),(15,1),(16,1),(17,1),(18,1),(19,3),(20,2),(21,1),(22,1),(23,1),(24,2),(25,2),(26,2),(27,1),(28,1),(29,2),(30,1),(31,1),(32,1),(33,1),(34,2),(35,1),(36,1),(37,1),(38,1),(39,1),(40,3),(41,1),(42,1),(43,2),(44,1),(45,1),(46,1),(47,1),(48,1),(49,1),(50,1);
INSERT INTO scenic_spot_tag (scenic_spot_id,tag_id) VALUES
(13,3),(14,4),(15,4),(16,4),(17,4),(18,4),(19,2),(20,3),(21,4),(22,4),(23,4),(24,3),(25,3),(26,3),(27,4),(28,4),(29,3),(30,4),(31,4),(32,4),(33,4),(34,3),(35,4),(36,4),(37,4),(38,4),(39,4),(40,2),(41,4),(42,4),(43,3),(44,4),(45,4),(46,4),(47,4),(48,4),(49,4),(50,4);
-- 联网补充资料（2026-11-19）；百科摘录遵循 CC BY-SA，来源见同目录资料文件。
UPDATE scenic_spot SET address='北京市东城区景山前街4号', detail='故宫博物院，又称北京故宫，是位于中华人民共和国北京紫禁城内的博物馆。民国元年（1912年）清帝溥仪退位后仍居于宫内。至民国十三年（1924年）十一月五日，黄郛摄政内阁公布修正清室优待条件第五条，废除皇帝尊号，并将溥仪驱逐出宫。政府代表李煜瀛、京师警卫司令鹿锺麟、警察总监张璧，于六日接管皇宫，封存文物。后经摄政内阁核准，经一年之整理，故宫博物院于民国十四年国庆节（1925年10月10日）正式成立开幕。它位于北京中轴线的中心，占地面积100余万平方米，建筑面积约15万平方米；始建于明成祖朱棣永乐四年（1406年），永乐十八年（1420年）落成；藏品也主要是以明、清两代皇宫及其收藏为基础。2012年单日最高客流量突破18万人次…', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a7/Forbidden_City_Beijing_Shenwumen_Gate.JPG/960px-Forbidden_City_Beijing_Shenwumen_Gate.JPG' WHERE id=1;
UPDATE scenic_spot SET address='北京市东城区天坛路甲1号', detail='天坛（满语：ᠠᠪᡣᠠᡞᠮᡠᡴ᠋ᡩᡝ᠋ᡥᡠᠨ，罗马化：abkai mukdehun），位于北京市东城区，是明清两朝皇帝祭天、祈谷和祈雨的场所。天坛始建于明成祖永乐十八年（公元1420年），原名“天地坛”，明嘉靖九年（公元1530年）在北京北郊另建祭祀地神的地坛，并改名为“天坛”。 天坛占地约273万平方米，是故宫面积的四倍，是现存中国古代规模最大、伦理等级最高的祭祀建筑群。1961年3月，天坛被国务院公布为第一批全国重点文物保护单位之一。1998年，“北京皇家祭坛—天坛”被列为世界文化遗产，亦为2024年7月27日所入选的另一项世界遗产“北京中轴线——中国理想都城秩序的杰作”的一部分。现时天坛公园还包括九坛八庙中的祈谷坛…', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/5/5f/Temple_of_Heaven_20160323_01.jpg/960px-Temple_of_Heaven_20160323_01.jpg' WHERE id=2;
UPDATE scenic_spot SET address='北京市海淀区宫门前街甲23号', detail='颐和园是清朝的皇家行宫和大型皇家园林，位于中国北京市海淀区西北，占地297公顷，主要由万寿山万寿山 (北京)和昆明湖组成。颐和园修建于清朝乾隆年间（原名清漪园），重建于光绪年间，曾属于清朝北京西郊三山五园之一。颐和园素以人工建筑与自然山水巧妙结合的造园手法著称于世，是中国园林艺术顶峰时期的代表。1998年12月2日，颐和园被评为世界文化遗产。', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/0/06/%E9%A2%90%E5%92%8C%E5%9B%AD%E4%B8%87%E5%AF%BF%E5%B1%B1%E4%BD%9B%E9%A6%99%E9%98%81.jpg/960px-%E9%A2%90%E5%92%8C%E5%9B%AD%E4%B8%87%E5%AF%BF%E5%B1%B1%E4%BD%9B%E9%A6%99%E9%98%81.jpg' WHERE id=3;
UPDATE scenic_spot SET address='北京市西城区文津街1号', detail='北海公园位于中华人民共和国北京市城区的中偏北部，故宫和景山的西北侧，始建于宋辽金时代，是世界上现存建园时间最早的皇家宫苑。北海的布局以琼华岛为主体，在岛的顶端建有标志性建筑永安寺白塔，与南岸的团城、北岸的宫苑群遥相呼应，相互借景，构成园林的南北中轴线。', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/3/32/Beihai_Park_65414.jpg/960px-Beihai_Park_65414.jpg' WHERE id=4;
UPDATE scenic_spot SET address='北京市西城区景山西街44号', detail='景山公园位于中华人民共和国北京市西城区的景山前街，西临北海，南与故宫神武门隔街相望，是元、明、清三代的御苑。公园坐落在明清北京城的中轴线上，公园中心的景山，曾是全城的制高点。 在元、明、清三代，景山及其附属建筑不仅是一座供游赏的皇家园林，还具有习射、停灵、祭祖、官学、躬耕、戏曲、宗教等多重功能。目前公园占地23公顷，园内松柏葱郁，游人如织，是北京皇城内独具特色的所在。  ', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/9/93/Jingshan_Park_from_north_gate_of_Forbidden_City.jpg/960px-Jingshan_Park_from_north_gate_of_Forbidden_City.jpg' WHERE id=5;
UPDATE scenic_spot SET address='北京市朝阳区北辰东路', detail='奥林匹克公园是位于中华人民共和国北京市朝阳区的体育园区，为2008年北京夏季奥运会与夏季残奥会、以及2022年北京冬季奥运会和冬季残奥会的北京赛区的核心区域。公园南起北土城东路，北至清河，东至安立路和北辰东路，西至林萃路和北辰西路，跨越北四环和北五环，总占地面积11.59平方公里，包括先前已经建成的国家奥林匹克体育中心（1990年亚洲运动会主会场）和一座森林公园。奥林匹克公园也是北京中轴线向北延长的工程，中轴线在公园设计中占据了重要的地位——中轴线由城市引出，穿过奥运场馆群，最终消失在森林公园的山水之间。 2008年赛时，奥林匹克公园设有包括主体育场国家体育场在内的10个比赛场馆、奥运村，以及相应的配套设施…', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/6/69/Olympic_Green_out_of_Beijing.svg/960px-Olympic_Green_out_of_Beijing.svg.png' WHERE id=6;
UPDATE scenic_spot SET address='浙江省杭州市西湖区西湖风景名胜区', detail='西湖位于中华人民共和国浙江省杭州旧城西侧，是中国大陆首批国家重点风景名胜区和中国十大风景名胜之一。中国主要的观赏性淡水湖泊之一。 西湖东靠杭州市区，其余三面环山，面积约6.39平方千米，南北长约3.2千米，东西宽约2.8千米，绕湖一周近15千米。西湖平均水深2.27米，水体容量约为1429万立方米。湖中被孤山、白堤、苏堤、杨公堤分隔，按面积大小分别为外西湖、西里湖（又称“后西湖”或“后湖”）、北里湖（又称“里西湖”）、小南湖（又称“南湖”）及岳湖等五片水面，其中外西湖面积最大。孤山是西湖中最大的天然岛屿，苏堤、白堤越过湖面，小瀛洲、湖心亭、阮公墩三个人工小岛鼎立于外西湖湖心，雷峰塔与保俶塔隔湖相映…', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/1/17/West_Lake%2C_Hangzhou_2025.jpg/960px-West_Lake%2C_Hangzhou_2025.jpg' WHERE id=7;
UPDATE scenic_spot SET address='浙江省杭州市西湖区法云弄1号', detail='灵隐寺，又称云林禅寺，位于杭州西湖西北面，在飞来峰与北高峰之间灵隐山山麓中，江南名刹，中国十大古刹之一，亦是南宋高僧济公的修行地。', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c2/Hangzhou_Lingyin-Temple_20161003.jpg/960px-Hangzhou_Lingyin-Temple_20161003.jpg' WHERE id=8;
UPDATE scenic_spot SET address='上海市黄浦区中山东一路', detail='外滩是上海市中心的一个区域，由一段沿黄浦江的马路和沿路的建筑和设施构成，为上海重要的地标之一。全长1.5公里，南起延安东路，北至苏州河上的外白渡桥，东面即黄浦江，西面是旧上海金融、外贸机构的集中地。外滩沿路坐拥二十多幢风格各异的历史建筑，有折衷主义的，也有文艺复兴式的，还有早期现代式的，故而被誉为“万国建筑博览群”。自上海开埠后，外滩就开始成为了上海乃至中国的金融及贸易中心，也被称为“东方华尔街”。', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e5/A_picture_from_China_every_day_101.jpg/960px-A_picture_from_China_every_day_101.jpg' WHERE id=9;
UPDATE scenic_spot SET address='江苏省苏州市姑苏区东北街178号', detail='拙政园，是中国江南一座园林，位于江苏省苏州市姑苏区平江街道东北街178号，始建于明朝正德年间，初为御史王献臣改佛寺以建。它是中国园林的杰出代表，中国四大名园之一，亦是江南私家花园典范。拙政园1961年被国务院列为首批全国重点文物保护单位，1991年被国家计委、旅游局、建设部列为国家级特殊游览参观点，1997年被联合国教科文组织与其它数座园林一同列为世界文化遗产。 拙政园始建于明正德四年（1509年），为明代弘治进士、御史王献臣弃官回乡后，在唐代陆龟蒙宅地和元代大弘寺旧址处拓建而成。取西晋文学家潘岳《闲居赋》中“筑室种树，逍遥自得……灌园鬻蔬，以供朝夕之膳……此亦拙者之为政也”句意，将此园命名为拙政园…', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/2/27/Humble_Administrator%27s_Garden_Suzhou_November_2017_008.jpg/960px-Humble_Administrator%27s_Garden_Suzhou_November_2017_008.jpg' WHERE id=10;
UPDATE scenic_spot SET address='江苏省苏州市姑苏区平江路' WHERE id=11;
UPDATE scenic_spot SET address='福建省厦门市思明区鼓浪屿', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/0/0f/%E9%BC%93%E6%B5%AA%E5%B1%BF_-_panoramio.jpg/960px-%E9%BC%93%E6%B5%AA%E5%B1%BF_-_panoramio.jpg' WHERE id=12;
UPDATE scenic_spot SET address='浙江省杭州市西湖区天目山路518号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/2/20/Xixi_Wetland_Park%2C_Hangzhou%2C_China.jpg/960px-Xixi_Wetland_Park%2C_Hangzhou%2C_China.jpg' WHERE id=13;
UPDATE scenic_spot SET address='浙江省杭州市西湖区南山路15号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/5/50/Leifeng_Pagoda_at_Dusk.jpg/960px-Leifeng_Pagoda_at_Dusk.jpg' WHERE id=14;
UPDATE scenic_spot SET address='浙江省杭州市拱墅区拱宸桥及运河沿岸' WHERE id=15;
UPDATE scenic_spot SET address='浙江省杭州市西湖区孤山路25号（孤山馆区）', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/7/7d/Main_Hall_of_Zhejiang_Museum_Gushan_Branch_2012.JPG/960px-Main_Hall_of_Zhejiang_Museum_Gushan_Branch_2012.JPG' WHERE id=16;
UPDATE scenic_spot SET address='上海市黄浦区福佑路168号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/4/45/Shanghai_-_Yu_Garden_-_0035.jpg/960px-Shanghai_-_Yu_Garden_-_0035.jpg' WHERE id=17;
UPDATE scenic_spot SET address='上海市黄浦区人民大道201号（人民广场馆）', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a7/20694-Shanghai_%2832225501024%29.jpg/960px-20694-Shanghai_%2832225501024%29.jpg' WHERE id=18;
UPDATE scenic_spot SET address='上海市浦东新区世纪大道1号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1f/Oriental_Pearl_Tower_in_Shanghai.jpg/960px-Oriental_Pearl_Tower_in_Shanghai.jpg' WHERE id=19;
UPDATE scenic_spot SET address='上海市浦东新区锦绣路1001号' WHERE id=20;
UPDATE scenic_spot SET address='江苏省苏州市姑苏区留园路338号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/9/93/Lingering_Garden_8.jpg/960px-Lingering_Garden_8.jpg' WHERE id=21;
UPDATE scenic_spot SET address='江苏省苏州市姑苏区虎丘山门内8号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/d/dd/Pagoda_Yunyan_Ta.jpg/960px-Pagoda_Yunyan_Ta.jpg' WHERE id=22;
UPDATE scenic_spot SET address='江苏省苏州市姑苏区东北街204号（本馆）', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/4/42/%E8%8B%8F%E5%B7%9E%E5%8D%9A%E7%89%A9%E9%A6%86%C2%B7%E8%8B%8F%E5%B7%9E%C2%B7%E8%A5%BF%E5%8D%97%E5%90%91%E4%B8%9C%E5%8C%97.jpg/960px-%E8%8B%8F%E5%B7%9E%E5%8D%9A%E7%89%A9%E9%A6%86%C2%B7%E8%8B%8F%E5%B7%9E%C2%B7%E8%A5%BF%E5%8D%97%E5%90%91%E4%B8%9C%E5%8C%97.jpg' WHERE id=23;
UPDATE scenic_spot SET address='江苏省苏州市苏州工业园区金鸡湖沿岸', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/0/09/Jinji_Lake_Suzhou_November_2017_002.jpg/960px-Jinji_Lake_Suzhou_November_2017_002.jpg' WHERE id=24;
UPDATE scenic_spot SET address='福建省厦门市思明区虎园路25号' WHERE id=25;
UPDATE scenic_spot SET address='福建省厦门市思明区环岛南路及环岛东路沿线' WHERE id=26;
UPDATE scenic_spot SET address='福建省厦门市思明区思明南路515号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/7/71/South_Putuo_Temple_07235-Xiamen_%2848814044816%29.jpg/960px-South_Putuo_Temple_07235-Xiamen_%2848814044816%29.jpg' WHERE id=27;
UPDATE scenic_spot SET address='福建省厦门市集美区集美学村', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/4/4c/Jimei_School_Village_20250717.jpg/960px-Jimei_School_Village_20250717.jpg' WHERE id=28;
UPDATE scenic_spot SET address='四川省成都市成华区熊猫大道1375号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/4/4c/Chengdu_Research_Base_Eingang.jpg/960px-Chengdu_Research_Base_Eingang.jpg' WHERE id=29;
UPDATE scenic_spot SET address='四川省成都市武侯区武侯祠大街231号' WHERE id=30;
UPDATE scenic_spot SET address='四川省成都市青羊区青华路37号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e1/Du_Fu_cao_tang.jpg/960px-Du_Fu_cao_tang.jpg' WHERE id=31;
UPDATE scenic_spot SET address='四川省成都市青羊区宽巷子、窄巷子及井巷子', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d4/Chengdu_travel_045_%2836150300546%29.jpg/960px-Chengdu_travel_045_%2836150300546%29.jpg' WHERE id=32;
UPDATE scenic_spot SET address='四川省成都市青羊区小河街1号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/2/23/%E6%88%90%E9%83%BD%E5%8D%9A%E7%89%A9%E9%A6%86%E6%AD%A3%E9%97%A8.jpg/960px-%E6%88%90%E9%83%BD%E5%8D%9A%E7%89%A9%E9%A6%86%E6%AD%A3%E9%97%A8.jpg' WHERE id=33;
UPDATE scenic_spot SET address='四川省成都市青羊区祠堂街9号' WHERE id=34;
UPDATE scenic_spot SET address='陕西省西安市临潼区秦陵北路', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/%E7%A7%A6%E5%A7%8B%E7%9A%87%E5%B8%9D%E9%99%B5%C2%B7%E7%A7%A6%E5%A7%8B%E7%9A%87%E9%99%B5%C2%B7%E8%A5%BF%E5%AE%89%E8%87%A8%E6%BD%BC%C2%B7%EF%BC%88%E5%B0%81%E5%9C%9F%E6%AD%A3%E5%8C%97%E5%81%B4%EF%BC%89.jpg/960px-%E7%A7%A6%E5%A7%8B%E7%9A%87%E5%B8%9D%E9%99%B5%C2%B7%E7%A7%A6%E5%A7%8B%E7%9A%87%E9%99%B5%C2%B7%E8%A5%BF%E5%AE%89%E8%87%A8%E6%BD%BC%C2%B7%EF%BC%88%E5%B0%81%E5%9C%9F%E6%AD%A3%E5%8C%97%E5%81%B4%EF%BC%89.jpg' WHERE id=35;
UPDATE scenic_spot SET address='陕西省西安市碑林区南大街永宁门等城门入口', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/3/32/City_wall_of_Xi%27an_51550-Xian_%2827959363326%29.jpg/960px-City_wall_of_Xi%27an_51550-Xian_%2827959363326%29.jpg' WHERE id=36;
UPDATE scenic_spot SET address='陕西省西安市雁塔区慈恩路1号大慈恩寺内', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/1/13/Giant_Wild_Goose_Pagoda.jpg/960px-Giant_Wild_Goose_Pagoda.jpg' WHERE id=37;
UPDATE scenic_spot SET address='陕西省西安市雁塔区小寨东路91号（本馆）', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/4/43/%E9%99%95%E5%8E%86%E5%8D%9A%E6%AD%A3%E9%97%A8.jpg/960px-%E9%99%95%E5%8E%86%E5%8D%9A%E6%AD%A3%E9%97%A8.jpg' WHERE id=38;
UPDATE scenic_spot SET address='陕西省西安市雁塔区芙蓉西路99号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/5/5c/Tang_Paradise_2.jpg/960px-Tang_Paradise_2.jpg' WHERE id=39;
UPDATE scenic_spot SET address='陕西省西安市雁塔区慈恩路至雁南一路步行街', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e2/%E9%9B%81%E5%A1%94_%E5%A4%A7%E5%94%90%E4%B8%8D%E5%A4%9C%E5%9F%8E%E5%92%8C%E5%A4%A7%E9%9B%81%E5%A1%94.jpg/960px-%E9%9B%81%E5%A1%94_%E5%A4%A7%E5%94%90%E4%B8%8D%E5%A4%9C%E5%9F%8E%E5%92%8C%E5%A4%A7%E9%9B%81%E5%A1%94.jpg' WHERE id=40;
UPDATE scenic_spot SET address='江苏省南京市玄武区中山东路321号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3e/Banner_of_Nanjing_Museum%2C_2015-06-20.jpg/960px-Banner_of_Nanjing_Museum%2C_2015-06-20.jpg' WHERE id=41;
UPDATE scenic_spot SET address='江苏省南京市玄武区石象路7号钟山风景区', cover_image_url='https://upload.wikimedia.org/wikipedia/commons/a/aa/Hall_of_Sun_Yat-sen_Mausoleum.jpg' WHERE id=42;
UPDATE scenic_spot SET address='江苏省南京市玄武区玄武巷1号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/7/7a/Xuanwuhu.jpg/960px-Xuanwuhu.jpg' WHERE id=43;
UPDATE scenic_spot SET address='江苏省南京市秦淮区贡院街及秦淮河沿岸' WHERE id=44;
UPDATE scenic_spot SET address='江苏省南京市玄武区石象路7号钟山风景区', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d1/Nanjing_Ming_Xiaoling_2017.11.11_08-10-27.jpg/960px-Nanjing_Ming_Xiaoling_2017.11.11_08-10-27.jpg' WHERE id=45;
UPDATE scenic_spot SET address='江苏省南京市秦淮区箍桶巷及周边街区' WHERE id=46;
UPDATE scenic_spot SET address='北京市东城区东长安街16号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/0/08/62684-Beijing-Tiananmen-Square_%2828609003992%29.jpg/960px-62684-Beijing-Tiananmen-Square_%2828609003992%29.jpg' WHERE id=47;
UPDATE scenic_spot SET address='北京市西城区前海、后海及西海沿岸', cover_image_url='https://upload.wikimedia.org/wikipedia/commons/9/95/Shishahai.jpg' WHERE id=48;
UPDATE scenic_spot SET address='北京市延庆区八达岭镇', cover_image_url='https://upload.wikimedia.org/wikipedia/commons/c/c4/GreatWall_Badaling.jpg' WHERE id=49;
UPDATE scenic_spot SET address='北京市东城区雍和宫大街12号', cover_image_url='https://thumb.wikimedia.org/wikipedia/commons/thumb/8/8a/Lascar_Lama_temple_%284478042700%29.jpg/960px-Lascar_Lama_temple_%284478042700%29.jpg' WHERE id=50;
UPDATE scenic_spot SET opening_hours='09:00-17:00，16:00停止入馆；周一闭馆，法定节假日及旺季延时以公告为准' WHERE id IN (41,47);
UPDATE scenic_spot SET opening_hours='11月至次年2月08:00-17:30，16:30停止入园；3月至10月07:30-18:00，17:00停止入园' WHERE id=29;
UPDATE scenic_spot SET opening_hours='07:30-17:30，17:00停止入园；实名分时预约' WHERE id=8;
COMMIT;

-- ALTER TABLE 会隐式提交，放在数据事务提交之后。
ALTER TABLE app_user AUTO_INCREMENT = 1;
ALTER TABLE favorite AUTO_INCREMENT = 1;
ALTER TABLE travel_plan AUTO_INCREMENT = 1;
ALTER TABLE plan_day AUTO_INCREMENT = 1;
ALTER TABLE plan_item AUTO_INCREMENT = 1;
