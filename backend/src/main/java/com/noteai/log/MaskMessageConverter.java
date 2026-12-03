package com.noteai.log;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Logback 转换器：{@code %maskedMsg}。
 * 输出日志消息前统一做敏感信息脱敏，保证任何地方（含第三方库）打出的密码 / token 都不会落盘。
 */
public class MaskMessageConverter extends ClassicConverter {
    @Override
    public String convert(ILoggingEvent event) {
        return LogMasker.maskText(event.getFormattedMessage());
    }
}
