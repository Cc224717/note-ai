-- 演示数据：新增 4 名学生 + CS 细分主题 + 每人 5 篇详细笔记（其中 1 篇待审核）
-- 密码均为 123456
USE note_ai;

-- ---------- 分类（计算机相关细分） ----------
INSERT IGNORE INTO categories (id, name, description, color, parent_id, created_at) VALUES
('top-cs-net', '计算机网络', '协议、路由与传输层', '#0ea5e9', 'sub-cs', '2025-01-01T00:00:00.000Z'),
('top-cs-db', '数据库', '关系模型、SQL 与事务', '#10b981', 'sub-cs', '2025-01-01T00:00:00.000Z'),
('top-cs-ai', '人工智能', '机器学习与深度学习基础', '#f59e0b', 'sub-cs', '2025-01-01T00:00:00.000Z'),
('top-cs-se', '软件工程', '需求、设计与工程实践', '#8b5cf6', 'sub-cs', '2025-01-01T00:00:00.000Z');

-- ---------- 用户 ----------
INSERT INTO users (id, username, password_hash, nickname, avatar, role, status, created_at) VALUES
('u-bob', 'bob', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '小林',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=bob', 'student', 'normal', '2026-11-28T08:00:00.000Z'),
('u-carol', 'carol', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '小陈',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=carol', 'student', 'normal', '2026-11-29T09:20:00.000Z'),
('u-dave', 'dave', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '小戴',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=dave', 'student', 'normal', '2026-11-30T10:15:00.000Z'),
('u-emma', 'emma', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '小艾',
 'https://api.dicebear.com/7.x/avataaars/svg?seed=emma', 'student', 'normal', '2026-12-01T11:40:00.000Z')
ON DUPLICATE KEY UPDATE nickname=VALUES(nickname), avatar=VALUES(avatar);

-- ---------- 标签 ----------
INSERT IGNORE INTO tags (id, name) VALUES
('tag-algo', '算法'),
('tag-tree', '树'),
('tag-graph', '图'),
('tag-dp', '动态规划'),
('tag-os', '操作系统'),
('tag-process', '进程'),
('tag-memory', '内存管理'),
('tag-sync', '同步'),
('tag-tcp', 'TCP'),
('tag-http', 'HTTP'),
('tag-sql', 'SQL'),
('tag-txn', '事务'),
('tag-index', '索引'),
('tag-ml', '机器学习'),
('tag-nn', '神经网络'),
('tag-req', '需求分析'),
('tag-uml', 'UML'),
('tag-test', '测试');

-- ---------- 笔记：小林（数据结构 / 算法） ----------
INSERT INTO notes (id, title, summary, cover, content, author_id, subject_id, topic_id,
                   is_public, status, likes, favorites, created_at, updated_at) VALUES
('note-bob-1', '二叉树遍历三种方式对比与实现要点',
 '先序、中序、后序与层序遍历的递归/迭代写法，以及适用场景。',
 'https://placehold.co/600x360/1677ff/ffffff?text=Binary+Tree',
 '# 二叉树遍历三种方式对比与实现要点

## 1. 为什么要掌握遍历
二叉树是树形结构的基础，遍历决定了：
- 表达式树求值顺序
- BST 有序输出（中序）
- 序列化 / 反序列化格式
- 层序 BFS 求最短层数、右侧视图等

## 2. 四种常见遍历

| 名称 | 顺序 | 典型用途 |
|------|------|----------|
| 先序 | 根→左→右 | 复制树、前缀表达式 |
| 中序 | 左→根→右 | BST 升序输出 |
| 后序 | 左→右→根 | 销毁节点、后缀表达式 |
| 层序 | 按层 BFS | 最短路径层、层级聚合 |

## 3. 递归模板（以中序为例）

```text
inorder(node):
  if node == null: return
  inorder(node.left)
  visit(node)
  inorder(node.right)
```

递归优雅，但深度过大时可能栈溢出；面试常要求写出**迭代版**。

## 4. 迭代中序（显式栈）

1. 指针 `cur` 指向根
2. 一路把左孩子压栈，直到为空
3. 弹出并访问，然后转向右子树
4. 重复直到栈空且 `cur` 为空

关键点：访问时机在「左子树走完之后」。

## 5. 层序遍历

使用队列：
1. 根入队
2. 每次取出队首，左右孩子入队
3. 可用「本层数量」变量区分层级

## 6. 易错点
- 空树 / 单节点边界
- 先序与中序混淆 visit 位置
- 层序忘记记录本层 size 导致层级错乱

## 7. 练习建议
先默写递归三遍，再写迭代；最后做「锯齿层序」「右侧视图」巩固。
',
 'u-bob', 'sub-cs', 'top-cs-ds', 1, 'published', 28, 9,
 '2026-11-28T14:00:00.000Z', '2026-11-28T14:00:00.000Z'),

('note-bob-2', '图的 BFS / DFS：最短路与连通分量',
 '邻接表存图、BFS 无权最短路、DFS 求连通分量与环检测入门。',
 'https://placehold.co/600x360/3b82f6/ffffff?text=Graph',
 '# 图的 BFS / DFS：最短路与连通分量

## 1. 图的表示
课设与刷题优先用**邻接表**：
- 空间 O(V+E)
- 遍历邻居高效

邻接矩阵适合稠密图或需要 O(1) 判断边是否存在的场景。

## 2. BFS（广度优先）
从源点出发，按「距离远近」层层扩展。

**无权图最短路**：第一次访问到目标点时的层数即最短边数。

模板要点：
- `visited` 入队时标记，避免重复入队
- 队列存节点；可同时存 dist

## 3. DFS（深度优先）
沿一条路走到底再回溯。常用于：
- 连通分量计数
- 拓扑排序（有向无环）
- 环检测（染色 / 递归栈）

## 4. 连通分量示例思路
对每个未访问节点启动一次 DFS/BFS，分量数 +1。

## 5. 与二叉树的关系
二叉树可看作每个节点出度 ≤ 2 的特殊图；但图可能有环，必须用 `visited`。

## 6. 小结
- 求「最少边数」→ BFS
- 求「整块连通区域」→ DFS/BFS 均可
- 有权最短路再学 Dijkstra / 堆优化
',
 'u-bob', 'sub-cs', 'top-cs-ds', 1, 'published', 22, 7,
 '2026-11-29T15:10:00.000Z', '2026-11-29T15:10:00.000Z'),

('note-bob-3', '动态规划入门：从斐波那契到背包',
 '用重叠子问题与最优子结构理解 DP，并对比递归记忆化与递推。',
 'https://placehold.co/600x360/6366f1/ffffff?text=DP',
 '# 动态规划入门：从斐波那契到背包

## 1. 什么时候用 DP
同时满足：
1. **最优子结构**：大问题最优解包含子问题最优解
2. **重叠子问题**：子问题被反复计算

若只有最优子结构但无重叠，更像分治。

## 2. 斐波那契
朴素递归指数爆炸；记忆化或递推变为 O(n)。

递推：
`dp[i] = dp[i-1] + dp[i-2]`

空间可滚成两个变量。

## 3. 0-1 背包直觉
物品要么选要么不选：
`dp[i][w] = max(dp[i-1][w], dp[i-1][w-weight[i]] + value[i])`

一维优化时容量循环要**倒序**，防止同一物品被多次选用。

## 4. 做题步骤
1. 定义状态含义（最难）
2. 写转移方程
3. 定初值与遍历顺序
4. 推导样例验证

## 5. 常见题型地图
- 线性 DP：爬楼梯、最大子数组
- 背包：0-1 / 完全
- 区间 DP：石子合并
- 树形 DP：打家劫舍 III

先把状态说清楚，再写代码，正确率会高很多。
',
 'u-bob', 'sub-cs', 'top-cs-ds', 1, 'published', 31, 11,
 '2026-11-30T16:20:00.000Z', '2026-11-30T16:20:00.000Z'),

('note-bob-4', '哈希表与冲突处理：链地址 vs 开放寻址',
 '哈希函数设计原则、冲突解决策略，以及 Java HashMap 的简单对照。',
 'https://placehold.co/600x360/0ea5e9/ffffff?text=Hash',
 '# 哈希表与冲突处理

## 1. 核心思想
把 key 映射到数组下标，期望平均 O(1) 查找。

## 2. 好的哈希函数
- 均匀分散
- 计算快
- 确定性

整数可用取模；字符串常用多项式滚动哈希。

## 3. 冲突不可避免
生日悖论告诉我们：装载因子升高后冲突概率上升。

### 链地址法
每个槽挂链表（或红黑树）。Java `HashMap` 在链表过长时树化。

### 开放寻址
冲突后在表内探测下一个空位：线性探测、二次探测、双重哈希。

## 4. 装载因子
`α = n / m`。过大则查找变慢，需要扩容 rehash。

## 5. 应用
去重、计数、两数之和、缓存索引等。

理解冲突与扩容，比背 API 更重要。
',
 'u-bob', 'sub-cs', 'top-cs-ds', 1, 'published', 19, 6,
 '2026-12-01T09:30:00.000Z', '2026-12-01T09:30:00.000Z'),

('note-bob-5', '堆与优先队列：TopK 与堆排序思路',
 '二叉堆性质、上浮下沉，以及用小根堆求 TopK 的模板（待审核）。',
 'https://placehold.co/600x360/E6A23C/ffffff?text=Heap',
 '# 堆与优先队列：TopK 与堆排序思路

> 本文已提交审核，等待管理员处理。

## 1. 二叉堆
完全二叉树；大根堆满足父 ≥ 子，小根堆相反。

常用数组下标：
- 父：`(i-1)/2`
- 左：`2i+1`，右：`2i+2`

## 2. 基本操作
- `push`：尾部插入后上浮
- `pop`：根与尾交换，删除尾，再下沉

## 3. TopK 模板
求最大的 K 个数：维护大小为 K 的**小根堆**。
- 堆顶是当前第 K 大
- 新元素更大则替换堆顶

空间 O(K)，适合海量数据。

## 4. 堆排序概览
建堆 → 反复把堆顶换到末尾并缩小堆 → 得到有序序列。时间 O(n log n)，不稳定。

## 5. 练习
- 数组中的第 K 个最大元素
- 前 K 个高频元素
- 数据流中位数（对顶堆）
',
 'u-bob', 'sub-cs', 'top-cs-ds', 1, 'pending', 0, 0,
 '2026-12-02T18:00:00.000Z', '2026-12-02T18:00:00.000Z');

-- ---------- 笔记：小陈（操作系统 / 网络） ----------
INSERT INTO notes (id, title, summary, cover, content, author_id, subject_id, topic_id,
                   is_public, status, likes, favorites, created_at, updated_at) VALUES
('note-carol-1', '进程与线程：区别、切换与状态机',
 '从 PCB、地址空间到用户态线程，梳理进程线程模型与上下文切换成本。',
 'https://placehold.co/600x360/3b82f6/ffffff?text=Process',
 '# 进程与线程：区别、切换与状态机

## 1. 进程是什么
进程是资源分配的基本单位：独立地址空间、打开文件表、PCB 等。

## 2. 线程是什么
线程是 CPU 调度的基本单位，同进程内共享地址空间与大部分资源，各有独立栈与寄存器上下文。

## 3. 对比表

| 维度 | 进程 | 线程 |
|------|------|------|
| 地址空间 | 独立 | 共享 |
| 创建成本 | 高 | 相对低 |
| 通信 | IPC | 直接读写共享内存 |
| 崩溃影响 | 相对隔离 | 一崩俱崩（同进程） |

## 4. 进程状态
就绪 → 运行 → 阻塞；还有创建、终止等。调度器在就绪队列中选进程/线程上 CPU。

## 5. 上下文切换
保存/恢复寄存器、切换页表（进程级）、刷新 TLB 等，昂贵但必要。

## 6. 学习建议
结合 `ps`、`top`，并阅读一次「用户态/内核态」切换路径，印象更深。
',
 'u-carol', 'sub-cs', 'top-cs-os', 1, 'published', 25, 8,
 '2026-11-29T11:00:00.000Z', '2026-11-29T11:00:00.000Z'),

('note-carol-2', '虚拟内存与页表：缺页中断发生了什么',
 '分页、TLB、缺页异常处理流程，以及 thrashing 的成因。',
 'https://placehold.co/600x360/6366f1/ffffff?text=VM',
 '# 虚拟内存与页表：缺页中断发生了什么

## 1. 为什么需要虚拟内存
- 让每个进程以为自己独占连续大地址空间
- 隔离保护
- 支持换页，物理内存可小于「宣称」的虚拟空间

## 2. 页与页框
虚拟页 ↔ 物理页框；映射关系存在页表。

多级页表降低页表本身占用；TLB 缓存热点翻译。

## 3. 缺页中断大致流程
1. CPU 访问地址，TLB/页表未命中有效映射
2. 陷入内核
3. 内核找到磁盘上的页或分配零页
4. 更新页表，恢复用户进程

## 4. 页面置换
物理页不够时选牺牲页：FIFO、LRU 近似、Clock 等。

## 5. 抖动（thrashing）
工作集过大，系统忙于换页几乎不做有效计算。解决：降并发、增大内存、局部性更好的算法。

## 6. 小结
虚拟内存 = 地址翻译 + 缺页处理 + 置换策略；先把「一次访存怎么走」画清楚。
',
 'u-carol', 'sub-cs', 'top-cs-os', 1, 'published', 27, 10,
 '2026-11-30T12:30:00.000Z', '2026-11-30T12:30:00.000Z'),

('note-carol-3', '同步原语：互斥锁、信号量与死锁条件',
 '临界区、锁粒度、PV 操作，以及死锁四个必要条件与预防思路。',
 'https://placehold.co/600x360/8b5cf6/ffffff?text=Sync',
 '# 同步原语：互斥锁、信号量与死锁

## 1. 临界区
多线程共享可变状态时，必须互斥进入临界区，否则出现竞态。

## 2. 互斥锁（Mutex）
同一时刻只有一个持有者。注意：
- 加锁范围尽量小
- 避免持锁调用未知耗时逻辑
- 防忘记解锁（RAII / finally）

## 3. 信号量
可理解为「资源计数」；P 申请，V 释放。能实现互斥，也能实现生产者-消费者。

## 4. 死锁四条件
1. 互斥
2. 持有并等待
3. 不可抢占
4. 循环等待

破坏任一条件即可预防；银行家算法属于避免策略。

## 5. 调试经验
死锁日志要打印「谁持有哪把锁」；可用超时锁做兜底（慎用）。
',
 'u-carol', 'sub-cs', 'top-cs-os', 1, 'published', 21, 7,
 '2026-12-01T13:45:00.000Z', '2026-12-01T13:45:00.000Z'),

('note-carol-4', 'TCP 三次握手与四次挥手精读',
 '结合状态机理解 SYN/ACK/FIN，以及 TIME_WAIT 存在的原因。',
 'https://placehold.co/600x360/0ea5e9/ffffff?text=TCP',
 '# TCP 三次握手与四次挥手精读

## 1. 为什么是三次
双方都要确认「自己的发送」和「对方的接收」能力；两次无法同时确认双方初始序号可靠同步。

## 2. 握手简图
1. 客户端 → SYN, seq=x
2. 服务端 → SYN+ACK, seq=y, ack=x+1
3. 客户端 → ACK, ack=y+1

进入 ESTABLISHED。

## 3. 挥手为何常为四次
TCP 全双工，每个方向各自关闭：
1. FIN
2. ACK
3. 对端 FIN
4. ACK

若对端把 ACK 与 FIN 合并，会出现「三次挥手」现象。

## 4. TIME_WAIT
主动关闭方等待 2MSL：
- 确保最后 ACK 可达
- 让旧重复报文在网络中消失，避免污染新连接

## 5. 常见面试追问
- 握手第三次丢了会怎样？
- 大量 TIME_WAIT 如何排查？
- SYN 洪水与 SYN Cookie
',
 'u-carol', 'sub-cs', 'top-cs-net', 1, 'published', 33, 12,
 '2026-12-02T10:20:00.000Z', '2026-12-02T10:20:00.000Z'),

('note-carol-5', 'HTTP 与 HTTPS：报文结构、状态码与 TLS 概览',
 '从请求行到证书校验，梳理 Web 通信基础（待审核）。',
 'https://placehold.co/600x360/E6A23C/ffffff?text=HTTP',
 '# HTTP 与 HTTPS：报文结构、状态码与 TLS 概览

> 待审核笔记。

## 1. HTTP 报文
请求：方法、路径、版本、头部、可选 Body  
响应：状态码、头部、Body

常用方法：GET（安全幂等）、POST、PUT、DELETE。

## 2. 状态码速记
- 2xx 成功
- 3xx 重定向
- 4xx 客户端错误（401/403/404）
- 5xx 服务端错误

## 3. HTTPS = HTTP + TLS
TLS 提供：
- 加密（防窃听）
- 完整性（防篡改）
- 认证（证书绑定域名）

握手协商密钥后，应用数据对称加密传输。

## 4. 与课设关联
前端 axios、后端 Spring 的 JSON API，本质上都是 HTTP；鉴权常见 Bearer Token 放在 Authorization 头。
',
 'u-carol', 'sub-cs', 'top-cs-net', 1, 'pending', 0, 0,
 '2026-12-03T08:50:00.000Z', '2026-12-03T08:50:00.000Z');

-- ---------- 笔记：小戴（数据库 / 软件工程） ----------
INSERT INTO notes (id, title, summary, cover, content, author_id, subject_id, topic_id,
                   is_public, status, likes, favorites, created_at, updated_at) VALUES
('note-dave-1', '关系模型与三大范式：设计表时少踩坑',
 '主键、外键、1NF/2NF/3NF 直觉，以及适度反范式的权衡。',
 'https://placehold.co/600x360/10b981/ffffff?text=RDB',
 '# 关系模型与三大范式

## 1. 关系模型要点
表（关系）由行（元组）与列（属性）组成；主键唯一标识一行；外键表达引用完整性。

## 2. 范式直觉
- **1NF**：属性原子，不要再塞「可拆分列表」
- **2NF**：非主属性完全依赖候选键（消除部分依赖）
- **3NF**：非主属性不传递依赖候选键

## 3. 例子
订单表里反复存客户地址全文 → 客户变更要改多行；拆成客户表更干净。

## 4. 反范式
读多写少时可冗余加速查询，但要接受一致性维护成本。

## 5. 课设对照
`notes.author_id` → `users.id`，`subject_id`/`topic_id` → `categories.id`，就是典型外键关联。
',
 'u-dave', 'sub-cs', 'top-cs-db', 1, 'published', 24, 9,
 '2026-11-30T09:00:00.000Z', '2026-11-30T09:00:00.000Z'),

('note-dave-2', 'SQL 进阶：JOIN、聚合与执行顺序',
 'INNER/LEFT JOIN 区别，GROUP BY 与 HAVING，以及 SELECT 逻辑执行顺序。',
 'https://placehold.co/600x360/059669/ffffff?text=SQL',
 '# SQL 进阶：JOIN、聚合与执行顺序

## 1. JOIN 速览
- INNER：两边匹配才保留
- LEFT：左表全保留，右表无匹配则 NULL
- 自连接：同一表别名两次，常用于层级数据

## 2. 聚合
`COUNT/SUM/AVG/MAX/MIN` + `GROUP BY`  
过滤组用 `HAVING`，过滤行用 `WHERE`。

## 3. 逻辑执行顺序（简化）
FROM → JOIN → WHERE → GROUP BY → HAVING → SELECT → ORDER BY → LIMIT

理解顺序可解释「为何别名不能出现在 WHERE」。

## 4. 写查询检查清单
- 是否误用笛卡尔积
- NULL 是否影响 COUNT
- 分页是否稳定排序

## 5. 练习
统计每学科笔记数、每用户笔记数、待审核数量——正好对应管理看板。
',
 'u-dave', 'sub-cs', 'top-cs-db', 1, 'published', 29, 10,
 '2026-12-01T10:10:00.000Z', '2026-12-01T10:10:00.000Z'),

('note-dave-3', '事务 ACID 与隔离级别：脏读幻读一览',
 '原子性到持久性，以及读未提交到可串行化的现象差异。',
 'https://placehold.co/600x360/14b8a6/ffffff?text=ACID',
 '# 事务 ACID 与隔离级别

## 1. ACID
- Atomicity 原子性
- Consistency 一致性
- Isolation 隔离性
- Durability 持久性

## 2. 并发问题
脏读、不可重复读、幻读。

## 3. 隔离级别（从低到高）
1. Read Uncommitted
2. Read Committed（许多库默认）
3. Repeatable Read（MySQL InnoDB 默认，配合 MVCC/间隙锁）
4. Serializable

级别越高，并发度通常越低。

## 4. 实践建议
- 事务尽量短
- 明确更新条件，避免宽锁
- 关键钱/库存等关键路径要测并发

## 5. 与本项目
审核通过改 status、下架写 reject_reason，应在同一更新语句/事务语义下完成，避免读到中间态。
',
 'u-dave', 'sub-cs', 'top-cs-db', 1, 'published', 26, 8,
 '2026-12-02T11:25:00.000Z', '2026-12-02T11:25:00.000Z'),

('note-dave-4', '索引原理：B+Tree 为什么适合磁盘',
 '对比哈希索引与 B+Tree，理解最左前缀与覆盖索引。',
 'https://placehold.co/600x360/0d9488/ffffff?text=Index',
 '# 索引原理：B+Tree 为什么适合磁盘

## 1. 没有索引会怎样
全表扫描；数据量大时延迟不可接受。

## 2. B+Tree 特点
- 矮胖，减少磁盘 I/O 次数
- 叶子链表便于范围查询
- 内节点存键与指针，叶子存行或主键

## 3. 哈希索引
等值快，但不擅范围查询与排序。

## 4. 最左前缀
联合索引 `(a,b,c)` 可高效支持 `a` / `a,b` / `a,b,c`，单独 `b` 通常无法很好利用。

## 5. 设计建议
- 区分度高的列优先
- 避免过多索引拖慢写入
- 用 `EXPLAIN` 验证是否走索引
',
 'u-dave', 'sub-cs', 'top-cs-db', 1, 'published', 30, 11,
 '2026-12-02T19:40:00.000Z', '2026-12-02T19:40:00.000Z'),

('note-dave-5', '从需求到用例：软件工程需求分析笔记',
 '功能/非功能需求、用例要素，以及课设 NoteAI 的角色用例草稿（待审核）。',
 'https://placehold.co/600x360/E6A23C/ffffff?text=SE',
 '# 从需求到用例：软件工程需求分析笔记

> 待审核。

## 1. 需求分类
- 功能需求：用户能做什么
- 非功能需求：性能、安全、可用性、可维护性

## 2. 用例要素
参与者、前置条件、主成功场景、扩展、后置条件。

## 3. NoteAI 示例
**参与者**：学生、管理员  
**用例**：提交笔记审核  
1. 学生编辑并发布  
2. 状态变为 pending  
3. 管理员预览并通过/驳回  
4. 学生在「我的笔记」看到结果与理由

## 4. 验收标准 SMART
可测、可观察，例如「驳回必须填写理由，否则接口返回错误」。

## 5. 下一步
补序列图：前端 → `/api/admin/notes/{id}/review` → 更新 notes 表。
',
 'u-dave', 'sub-cs', 'top-cs-se', 1, 'pending', 0, 0,
 '2026-12-03T09:15:00.000Z', '2026-12-03T09:15:00.000Z');

-- ---------- 笔记：小艾（人工智能 / 软件工程） ----------
INSERT INTO notes (id, title, summary, cover, content, author_id, subject_id, topic_id,
                   is_public, status, likes, favorites, created_at, updated_at) VALUES
('note-emma-1', '机器学习三要素：模型、策略与算法',
 '用监督学习框架理解假设空间、损失函数与优化方法。',
 'https://placehold.co/600x360/f59e0b/ffffff?text=ML',
 '# 机器学习三要素：模型、策略与算法

## 1. 模型
假设空间里的函数集合，例如线性模型、决策树、神经网络。

## 2. 策略
用什么标准选「好」模型：损失函数 + 风险最小化（经验风险 / 结构风险）。

常见损失：平方损失、交叉熵、Hinge。

## 3. 算法
如何求解：梯度下降及其变体、解析解、集成学习的贪心分裂等。

## 4. 训练-验证-测试
切分数据防「偷看」测试集；用验证集调超参。

## 5. 过拟合
训练集很好、泛化差。手段：正则、早停、增广、简化模型。

把问题拆成「用什么模型、优化什么目标、怎么求」，学新算法会轻松很多。
',
 'u-emma', 'sub-cs', 'top-cs-ai', 1, 'published', 35, 13,
 '2026-12-01T08:20:00.000Z', '2026-12-01T08:20:00.000Z'),

('note-emma-2', '神经网络基础：感知机到反向传播直觉',
 '前向计算、激活函数、链式法则如何把误差传回各层参数。',
 'https://placehold.co/600x360/f97316/ffffff?text=NN',
 '# 神经网络基础：感知机到反向传播直觉

## 1. 感知机
线性可分问题的经典模型；XOR 需要更深层或非线性特征。

## 2. 多层网络
线性变换 + 非线性激活堆叠，提升表达能力。

常用激活：ReLU（快、缓解部分梯度问题）、Sigmoid/Tanh（饱和区梯度小）。

## 3. 前向与损失
输入 → 隐层 → 输出 → 与标签算 loss。

## 4. 反向传播直觉
损失对参数的梯度 = 局部梯度沿计算图相乘（链式法则）。框架自动求导，但要理解「梯度从哪来」。

## 5. 训练要点
学习率、batch size、初始化、归一化；先在小数据上 overfit 再谈泛化。
',
 'u-emma', 'sub-cs', 'top-cs-ai', 1, 'published', 32, 12,
 '2026-12-01T16:00:00.000Z', '2026-12-01T16:00:00.000Z'),

('note-emma-3', '评估指标：准确率、精确率、召回与 F1',
 '类别不平衡时为何不能只看 Accuracy，以及混淆矩阵读法。',
 'https://placehold.co/600x360/ea580c/ffffff?text=Metrics',
 '# 评估指标：准确率、精确率、召回与 F1

## 1. 混淆矩阵
TP / FP / FN / TN 四个格子把分类结果说清楚。

## 2. 指标
- Accuracy = (TP+TN)/全部
- Precision = TP/(TP+FP) 找得准不准
- Recall = TP/(TP+FN) 找得全不全
- F1 = 二者调和平均

## 3. 不平衡数据
99% 负类时，永远预测负类 Accuracy 也很高——这时要看 Recall/F1/AUC。

## 4. 阈值如何选
医疗筛查往往更重视召回；垃圾邮件可能更重视精确率。

## 5. 课设联想
内容审核也可看成分类：误通过（FP）与误驳回（FN）成本不同。
',
 'u-emma', 'sub-cs', 'top-cs-ai', 1, 'published', 23, 8,
 '2026-12-02T14:30:00.000Z', '2026-12-02T14:30:00.000Z'),

('note-emma-4', 'UML 类图与顺序图：把设计画清楚',
 '类关系（关联/聚合/依赖）与顺序图消息流，服务课设文档。',
 'https://placehold.co/600x360/8b5cf6/ffffff?text=UML',
 '# UML 类图与顺序图：把设计画清楚

## 1. 类图
展示类、属性、方法与关系：
- 关联 / 聚合 / 组合
- 泛化（继承）
- 依赖

## 2. NoteAI 例子
`AdminNoteController` 依赖 `AdminService`，`AdminService` 依赖 `NoteMapper`——适合画依赖箭头。

## 3. 顺序图
强调「时间线上谁调用谁」。例如审核：
浏览器 → 前端 → `/review` API → Service → Mapper → MySQL

## 4. 文档价值
答辩时一张顺序图比口述更清晰；注意消息名与真实接口一致。

## 5. 建议
先画 3～5 个核心用例的顺序图，再补类图，避免一开始过度细化。
',
 'u-emma', 'sub-cs', 'top-cs-se', 1, 'published', 18, 6,
 '2026-12-02T20:10:00.000Z', '2026-12-02T20:10:00.000Z'),

('note-emma-5', '软件测试基础：单元测试与接口测试清单',
 '测试金字塔、边界值，以及为本项目管理员审核接口列一份检查表（待审核）。',
 'https://placehold.co/600x360/E6A23C/ffffff?text=Test',
 '# 软件测试基础：单元测试与接口测试清单

> 待审核。

## 1. 测试金字塔
底层单元测试多、快；中间集成/接口；顶端少量 E2E。

## 2. 单元测试关注点
- 纯函数 / Service 规则
- 边界：空串、超长理由、非法状态迁移
- 异常路径：非 pending 不能审核

## 3. 接口测试示例（审核）
1. 管理员通过 pending → published
2. 驳回无理由 → 失败
3. 学生账号访问 `/api/admin/**` → 403
4. 下架 published → offline，广场不可见

## 4. 回归
每次改状态机后，把上述用例跑一遍，防止「能通过但不能驳回」之类回归。

## 5. 记录缺陷
复现步骤、期望/实际、环境（账号角色、笔记 id），方便同学协作。
',
 'u-emma', 'sub-cs', 'top-cs-se', 1, 'pending', 0, 0,
 '2026-12-03T10:05:00.000Z', '2026-12-03T10:05:00.000Z');

-- ---------- 笔记-标签关联 ----------
INSERT IGNORE INTO note_tags (note_id, tag_id) VALUES
('note-bob-1', 'tag-algo'), ('note-bob-1', 'tag-tree'),
('note-bob-2', 'tag-graph'), ('note-bob-2', 'tag-algo'),
('note-bob-3', 'tag-dp'), ('note-bob-3', 'tag-algo'),
('note-bob-4', 'tag-algo'),
('note-bob-5', 'tag-algo'),
('note-carol-1', 'tag-os'), ('note-carol-1', 'tag-process'),
('note-carol-2', 'tag-os'), ('note-carol-2', 'tag-memory'),
('note-carol-3', 'tag-os'), ('note-carol-3', 'tag-sync'),
('note-carol-4', 'tag-tcp'),
('note-carol-5', 'tag-http'),
('note-dave-1', 'tag-sql'),
('note-dave-2', 'tag-sql'),
('note-dave-3', 'tag-txn'),
('note-dave-4', 'tag-index'), ('note-dave-4', 'tag-sql'),
('note-dave-5', 'tag-req'), ('note-dave-5', 'tag-uml'),
('note-emma-1', 'tag-ml'),
('note-emma-2', 'tag-nn'), ('note-emma-2', 'tag-ml'),
('note-emma-3', 'tag-ml'),
('note-emma-4', 'tag-uml'),
('note-emma-5', 'tag-test');
