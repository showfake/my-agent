package com.myagent.myagent.chat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 供 {@link ChatStore} 共享的小型 JDBC 辅助方法。
 *
 * <p>设计缘由：SQL 字符串与手写 {@code setString(1..n)} 绑定曾经散落在每个数据访问方法中，
 * 这导致架构变更脆弱，且参数顺序容易出错。这些辅助方法集中了三件事：
 * <ul>
 *   <li>{@link #setParams} — 按位置绑定可变参数列表，并推断 JDBC 类型。</li>
 *   <li>{@link #executeUpdate} — 在调用方持有的连接上执行 INSERT/UPDATE/DELETE。</li>
 *   <li>{@link #query} — 执行 SELECT 并用 {@link RowMapper} 映射每一行。</li>
 * </ul>
 *
 * <p>注意：辅助方法从不打开或关闭连接。多个调用方会在同一事务内执行多条
 * 语句（例如归档 + 级联更新），因此连接仍由调用方持有。
 */
final class Sql {

    private Sql() {
    }

    /**
     * 将 {@code params} 按位置绑定到 {@code stmt}。
     *
     * <p>索引由循环位置推导，因此调用方需按 SQL 中出现的
     * 精确顺序传值 —— 无需再手动记录 {@code setString(3, ...)}。
     *
     * @throws IllegalArgumentException 当值的类型不受支持时
     */
    static void setParams(PreparedStatement stmt, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            int index = i + 1;
            if (value == null) {
                stmt.setNull(index, Types.NULL);
            } else if (value instanceof String s) {
                stmt.setString(index, s);
            } else if (value instanceof Instant t) {
                stmt.setString(index, t.toString());
            } else if (value instanceof Integer n) {
                stmt.setInt(index, n);
            } else if (value instanceof Long n) {
                stmt.setLong(index, n);
            } else if (value instanceof Boolean b) {
                stmt.setBoolean(index, b);
            } else if (value instanceof Enum<?> e) {
                stmt.setString(index, e.name());
            } else {
                throw new IllegalArgumentException("Unsupported SQL parameter type: " + value.getClass().getName());
            }
        }
    }

    /**
     * 在调用方持有的连接上执行 INSERT/UPDATE/DELETE。
     *
     * @return 驱动报告的受影响行数
     */
    static int executeUpdate(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setParams(statement, params);
            return statement.executeUpdate();
        }
    }

    /**
     * 在调用方持有的连接上执行 SELECT 并映射每一行。
     *
     * @param mapper 将当前 {@link ResultSet} 行映射为领域对象；不得
     *               推进游标（由循环驱动 {@code next()}）。
     */
    static <T> List<T> query(Connection connection, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> results = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    results.add(mapper.map(resultSet));
                }
            }
        }
        return results;
    }

    /**
     * 将 {@link ResultSet} 的当前行映射为领域对象。
     */
    @FunctionalInterface
    interface RowMapper<T> {
        T map(ResultSet resultSet) throws SQLException;
    }
}
