package com.noteai.log;

import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * MyBatis SQL 日志插件：每条 SQL 输出 语句 / 实参 / 耗时 / 影响行数或返回行数。
 * <ul>
 *   <li>正常：INFO 写入 sql.log（并输出到控制台）</li>
 *   <li>超过 slowSqlMs：额外 WARN 写入 slow.log</li>
 *   <li>执行失败：ERROR，并原样抛出异常</li>
 *   <li>敏感参数（password / token 等）脱敏；操作日志表自身的读写不记录，避免递归刷屏</li>
 * </ul>
 */
@Component
@Intercepts({
        @Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}),
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class})
})
public class SqlLogInterceptor implements Interceptor {
    private static final Logger SQL = LoggerFactory.getLogger(LogNames.SQL);
    private static final Logger SLOW = LoggerFactory.getLogger(LogNames.SLOW);
    private static final String SKIP_PREFIX = "com.noteai.mapper.OperationLogMapper.";
    private static final int MAX_SQL_LEN = 2000;
    private static final int MAX_PARAM_LEN = 100;

    private final LogProperties props;

    public SqlLogInterceptor(LogProperties props) {
        this.props = props;
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        MappedStatement ms = (MappedStatement) invocation.getArgs()[0];
        if (!props.isEnabled() || !props.isSqlLog() || ms.getId().startsWith(SKIP_PREFIX)) {
            return invocation.proceed();
        }

        String statement = shortId(ms.getId());
        String sql;
        String params;
        try {
            BoundSql boundSql = ms.getBoundSql(invocation.getArgs()[1]);
            sql = compact(boundSql.getSql());
            params = parameters(ms, boundSql, invocation.getArgs()[1]);
        } catch (Exception e) {
            sql = "(无法解析 SQL: " + e.getMessage() + ")";
            params = "[]";
        }
        String cmd = ms.getSqlCommandType() == SqlCommandType.UNKNOWN ? "SQL" : ms.getSqlCommandType().name();

        long start = System.nanoTime();
        try {
            Object result = invocation.proceed();
            long cost = (System.nanoTime() - start) / 1_000_000;
            String rows = result instanceof Collection<?> c ? "rows=" + c.size()
                    : result instanceof Integer n ? "affected=" + n : "";
            SQL.info("[{}] {} cost={}ms {} | {} | params={}", cmd, statement, cost, rows, sql, params);
            if (cost >= props.getSlowSqlMs()) {
                SLOW.warn("慢SQL [{}] {} cost={}ms | {} | params={}", cmd, statement, cost, sql, params);
            }
            return result;
        } catch (Throwable t) {
            long cost = (System.nanoTime() - start) / 1_000_000;
            Throwable root = t;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            SQL.error("[{}] {} 执行失败 cost={}ms error={} | {} | params={}", cmd, statement, cost,
                    root.getMessage(), sql, params);
            throw t;
        }
    }

    /** 还原 ? 占位符对应的实参，返回形如 [u-alice, 20] 的字符串 */
    private String parameters(MappedStatement ms, BoundSql boundSql, Object parameterObject) {
        List<ParameterMapping> mappings = boundSql.getParameterMappings();
        if (mappings == null || mappings.isEmpty() || parameterObject == null) {
            return mappings == null || mappings.isEmpty() ? "[]" : "[null]";
        }
        Configuration conf = ms.getConfiguration();
        TypeHandlerRegistry registry = conf.getTypeHandlerRegistry();
        List<String> out = new ArrayList<>();
        MetaObject meta = registry.hasTypeHandler(parameterObject.getClass()) ? null : conf.newMetaObject(parameterObject);
        for (ParameterMapping pm : mappings) {
            String prop = pm.getProperty();
            Object value;
            if (boundSql.hasAdditionalParameter(prop)) {
                value = boundSql.getAdditionalParameter(prop);
            } else if (meta == null) {
                value = parameterObject;
            } else {
                try {
                    value = meta.getValue(prop);
                } catch (Exception e) {
                    value = null;
                }
            }
            out.add(LogMasker.isSensitiveKey(prop) ? LogMasker.MASK : format(value));
        }
        return out.toString();
    }

    private String format(Object value) {
        if (value == null) return "null";
        if (value instanceof CharSequence s) {
            String t = s.toString().replaceAll("\\s+", " ");
            return LogMasker.truncate(t, MAX_PARAM_LEN);
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Date || value instanceof TemporalAccessor) {
            return String.valueOf(value);
        }
        return LogMasker.truncate(String.valueOf(value), MAX_PARAM_LEN);
    }

    private String compact(String sql) {
        String s = sql == null ? "" : sql.replaceAll("\\s+", " ").trim();
        return s.length() > MAX_SQL_LEN ? s.substring(0, MAX_SQL_LEN) + "...(共" + s.length() + "字)" : s;
    }

    /** com.noteai.mapper.UserMapper.findById -> UserMapper.findById */
    private String shortId(String id) {
        int last = id.lastIndexOf('.');
        if (last < 0) return id;
        int prev = id.lastIndexOf('.', last - 1);
        return id.substring(prev + 1);
    }
}
