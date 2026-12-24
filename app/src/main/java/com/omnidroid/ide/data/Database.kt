package com.omnidroid.ide.data

import android.content.Context
import androidx.room.*
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packageName: String,
    val type: String,
    val createdAt: Long,
    val targetSdk: Int,
    val minSdk: Int
) {
    fun toDomain(): IdeProject {
        return IdeProject(
            id = id,
            name = name,
            packageName = packageName,
            type = try { ProjectType.valueOf(type) } catch (_: Exception) { ProjectType.COMPOSE },
            createdAt = createdAt,
            targetSdk = targetSdk,
            minSdk = minSdk
        )
    }

    companion object {
        fun fromDomain(p: IdeProject): ProjectEntity {
            return ProjectEntity(
                id = p.id,
                name = p.name,
                packageName = p.packageName,
                type = p.type.name,
                createdAt = p.createdAt,
                targetSdk = p.targetSdk,
                minSdk = p.minSdk
            )
        }
    }
}

@Entity(
    tableName = "files",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class FileEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val path: String,
    val content: String,
    val isDirectory: Boolean
) {
    fun toDomain(): IdeFile {
        return IdeFile(
            id = id,
            projectId = projectId,
            name = name,
            path = path,
            content = content,
            isDirectory = isDirectory,
            language = Language.fromFileName(name)
        )
    }

    companion object {
        fun fromDomain(f: IdeFile): FileEntity {
            return FileEntity(
                id = f.id,
                projectId = f.projectId,
                name = f.name,
                path = f.path,
                content = f.content,
                isDirectory = f.isDirectory
            )
        }
    }
}

@Dao
interface IdeDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun getAllProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Query("SELECT * FROM files WHERE projectId = :projectId ORDER BY path ASC")
    fun getFilesForProject(projectId: String): Flow<List<FileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFiles(files: List<FileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: FileEntity)

    @Update
    suspend fun updateFile(file: FileEntity)

    @Query("DELETE FROM files WHERE id = :fileId")
    suspend fun deleteFileById(fileId: String)
}

@Database(entities = [ProjectEntity::class, FileEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ideDao(): IdeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "omnidroid_ide.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
