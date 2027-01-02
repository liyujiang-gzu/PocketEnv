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
package cn.qqtheme.pocketenv.project.store

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** 应用私有 SQLite 数据库：当前仅存派活任务（[DispatchTaskEntity]）。 */
@Database(entities = [DispatchTaskEntity::class], version = 1, exportSchema = false)
internal abstract class PocketEnvDatabase : RoomDatabase() {
    abstract fun dispatchTaskDao(): DispatchTaskDao

    companion object {
        private const val NAME = "pocketenv.db"

        @Volatile private var instance: PocketEnvDatabase? = null

        fun get(context: Context): PocketEnvDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, PocketEnvDatabase::class.java, NAME)
                    .build()
                    .also { instance = it }
            }
    }
}
