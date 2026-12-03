/**
 * NoteAI 日志模块。
 * <p>
 * 设计参考（GitHub 开源实践）：
 * <ul>
 *   <li>RuoYi-Vue {@code @Log} + LogAspect：注解驱动、异步落库、入参/出参开关、排除字段、耗时与状态</li>
 *   <li>devoracode/operate-log：SpEL 业务 ID / 条件 / 描述模板、recordOn、载荷截断与异常隔离</li>
 *   <li>flyhero/easy-log：运行时 {@link com.noteai.log.OperationLogContext} 注入变量</li>
 * </ul>
 * 本模块在此基础上增加课设所需能力：全 Controller 自动采集、文件分流（access/audit/sql/security/slow）、
 * 管理端日志中心（检索 / 统计 / 导出 / 在线 tail）。
 */
package com.noteai.log;
