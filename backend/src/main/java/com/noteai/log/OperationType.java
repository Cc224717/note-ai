package com.noteai.log;

/**
 * 操作类型。AUTO 仅用于注解默认值，表示按 HTTP 方法自动推断，不会入库。
 * <p>
 * 枚举取值对齐 RuoYi BusinessType / operate-log OperateType，并补充本项目特有的 AI / 审核等。
 */
public enum OperationType {
    AUTO("自动"),
    QUERY("查询"),
    CREATE("新增"),
    UPDATE("修改"),
    DELETE("删除"),
    SAVE("保存"),
    LOGIN("登录"),
    LOGOUT("登出"),
    REGISTER("注册"),
    UPLOAD("上传"),
    DOWNLOAD("下载"),
    IMPORT("导入"),
    EXPORT("导出"),
    REVIEW("审核"),
    AI("智能"),
    SECURITY("安全"),
    SYSTEM("系统"),
    OTHER("其他");

    private final String label;

    OperationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 按 HTTP 方法推断默认类型 */
    public static OperationType fromHttpMethod(String method) {
        if (method == null) return OTHER;
        return switch (method.toUpperCase()) {
            case "GET", "HEAD" -> QUERY;
            case "POST" -> CREATE;
            case "PUT", "PATCH" -> UPDATE;
            case "DELETE" -> DELETE;
            default -> OTHER;
        };
    }
}
