import com.huanshankeji.CommonDependencies
import com.huanshankeji.CommonGradleClasspathDependencies
import com.huanshankeji.CommonVersions

val projectBaseVersion = "0.9.0"
val isRelease = false

// Note that there is another Exposed version in the version catalog
val commonVersions =
    CommonVersions(kotlin = "2.4.21", kotlinCommon = "0.8.0-dev-commit-09e47adc157f303b79331be5bd75cc82a5cddf05", exposed = "1.1.1", testcontainers = "2.0.4", vertx = "5.0.10")
val commonDependencies = CommonDependencies(commonVersions)
val commonGradleClasspathDependencies = CommonGradleClasspathDependencies(commonVersions)

object DependencyVersions {
    val exposedGadtMapping = "0.4.0-dev-commit-6efac8e90cc36c4eb25b5220bf820382dcc9f017"

    // https://github.com/mysql/mysql-connector-j/tags
    val mysqlConnectorJ = "9.6.0"

    // https://mvnrepository.com/artifact/com.oracle.database.jdbc/ojdbc11
    // https://repo1.maven.org/maven2/com/oracle/database/jdbc/ojdbc11/
    val oracleJdbc = "23.26.1.0.0"

    // https://mvnrepository.com/artifact/com.microsoft.sqlserver/mssql-jdbc
    // https://github.com/microsoft/mssql-jdbc/releases
    val mssqlJdbc = "13.4.0.jre11"

    val hikaricp = "7.0.2"
}
