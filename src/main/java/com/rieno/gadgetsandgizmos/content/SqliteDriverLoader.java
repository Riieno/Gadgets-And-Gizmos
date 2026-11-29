package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.database.SqliteConnections;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

// Preserve existing database callers while the library owns driver selection
final class SqliteDriverLoader{
    private SqliteDriverLoader(){}

    static Connection connect(String url) throws SQLException, IOException{ return SqliteConnections.connect(url); }
    static boolean hasBundledDriverResource(){ return SqliteConnections.hasBundledDriverResource(); }
    static boolean isUsingBundledDriver(){ return SqliteConnections.isUsingBundledDriver(); }
}
