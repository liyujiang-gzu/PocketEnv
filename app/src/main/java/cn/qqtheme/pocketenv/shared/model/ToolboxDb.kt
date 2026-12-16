/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.shared.model

/**
 * 数据库账号脚本生成（MySQL / PostgreSQL），含 SQL 转义，供 [Toolbox] 调用。
 */
internal object ToolboxDb {
    /**
     * 生成「设置数据库默认用户名 / 密码」的脚本（方案 A：凭据落到 Ubuntu 侧数据库本身）。
     *
     * <p>只在已安装的 MySQL / PostgreSQL 上调用（入口在设置页对应工具行的「配置」）。脚本经
     * proot 以 root 运行，故 MySQL 走 root 的 socket 免密、PostgreSQL 走 peer 认证切到
     * `postgres` 系统用户，均无需已知口令即可管理账号。
     *
     * <p>用户名与密码按 SQL 标准把单引号翻倍转义（`'` → `''`），杜绝 SQL 注入；
     * 整段 SQL 用带引号的 heredoc（`<<'SQL'`）喂给客户端，避免 shell 再做变量展开。
     * 用户已存在时改为改密（幂等），不报错。
     *
     * @param toolId 工具 id，仅支持 `mysql` / `postgres`
     * @param user 登录用户名（非空）
     * @param password 密码（非空）
     * @return 可直接交给 `UbuntuProcess.runScript` 执行的脚本
     * @throws IllegalStateException 传入不支持的数据库类型
     */
    fun dbUserScript(
        toolId: String,
        user: String,
        password: String,
    ): String {
        val u = sqlEscape(user)
        val p = sqlEscape(password)
        return when (toolId) {
            "mysql" ->
                // root 走 socket 免密；@'localhost' 限本机连接，建用户幂等 + 改密 + 刷新权限
                "mysql <<'SQL'\n" +
                    "CREATE USER IF NOT EXISTS '" +
                    u +
                    "'@'localhost' IDENTIFIED BY '" +
                    p +
                    "';\n" +
                    "ALTER USER '" +
                    u +
                    "'@'localhost' IDENTIFIED BY '" +
                    p +
                    "';\n" +
                    "FLUSH PRIVILEGES;\n" +
                    "SQL\n"
            "postgres" ->
                // peer 认证：切到 postgres 系统用户跑 psql；角色存在则改密，否则创建（幂等）。
                // EXECUTE 的字符串用 dollar-quote 包裹：不受单引号影响，密码只需做一层 SQL 转义。
                // 但密码是任意字符串，可能本身就含某个 dollar-quote 定界符（如 $q$、$do$），把包裹
                // 它的字符串提前闭合而产生畸形 SQL。故两层定界符都按实际内容动态挑选不冲突的那个。
                run {
                    val createSql = "CREATE ROLE \"" + u + "\" WITH LOGIN PASSWORD '" + p + "'"
                    val alterSql = "ALTER ROLE \"" + u + "\" WITH PASSWORD '" + p + "'"
                    val execTag = pgDollarTag(createSql + alterSql, "q")
                    val body =
                        "  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '" +
                            u +
                            "') THEN\n" +
                            "    EXECUTE " +
                            execTag +
                            createSql +
                            execTag +
                            ";\n" +
                            "  ELSE\n" +
                            "    EXECUTE " +
                            execTag +
                            alterSql +
                            execTag +
                            ";\n" +
                            "  END IF;\n"
                    val doTag = pgDollarTag(body, "do")
                    "su postgres -c psql <<'SQL'\n" +
                        "DO " +
                        doTag +
                        " BEGIN\n" +
                        body +
                        "END " +
                        doTag +
                        ";\n" +
                        "SQL\n"
                }
            else -> throw IllegalStateException("未处理的数据库类型: " + toolId)
        }
    }

    /** SQL 字符串字面量转义：把单引号翻倍（`'` → `''`），防注入。 */
    private fun sqlEscape(value: String): String = value.replace("'", "''")

    /**
     * 为 dollar-quote 挑一个未在 [payload] 中出现的定界符，避免包裹被提前闭合。
     *
     * <p>依次尝试 `$base$`、`$base0$`、`$base1$`…，返回第一个不在 payload 里
     * 的。payload 是将被包裹的实际内容（含密码），故结果定界符必然不会在内容中途出现。
     */
    private fun pgDollarTag(
        payload: String,
        base: String,
    ): String {
        var tag = '$' + base + '$'
        var i = 0
        while (payload.contains(tag)) {
            tag = '$' + base + i + '$'
            i++
        }
        return tag
    }
}
