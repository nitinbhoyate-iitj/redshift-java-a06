import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.io.File;
import java.io.FileReader;
import java.io.BufferedReader;
import java.io.IOException;

/**
* Performs SQL DDL and SELECT queries on an Amazon Redshift database hosted on AWS.
*/
public class AmazonRedshift
{
/**
* Connection to database
*/
private Connection con;
/**
* TODO: Fill in AWS connection information.
*/
private String url = "jdbc:redshift://nitinbhoyate-a06.049400484886.ap-south-1.redshift-serverless.amazonaws.com:5439/dev";
private String uid = "admin";
private String pw = "DMYVYjurdr677";

/**
* Main method is only used for convenience. Use JUnit test file to verify your answer.
*
* @param args
*            none expected
* @throws SQLException
*             if a database error occurs
*/
public static void main(String[] args) throws SQLException
{
AmazonRedshift q = new AmazonRedshift();
q.connect();
q.drop();
q.create();
q.insert();
q.query1();
q.query2();
q.query3();
q.close();
}

/**
* Makes a connection to the database and returns connection to caller.
*
* @return connection
* @throws SQLException
*             if an error occurs
*/
public Connection connect() throws SQLException
{
// TODO: For connect to work you must configure your AWS connection info in the
// private instance variables at the top of the file.
// If connection fails, make sure to modify your VPC rules to allow inbound traffic
// to the database from your IP.
System.out.println("Connecting to database.");
try {
// Load Redshift JDBC driver
Class.forName("com.amazon.redshift.jdbc42.Driver");
// Create connection
con = DriverManager.getConnection(url, uid, pw);
System.out.println("Connected successfully!");
} catch (ClassNotFoundException e) {
System.err.println("Redshift JDBC driver not found. Make sure redshift-jdbc42-2.1.0.9.jar is in classpath.");
throw new SQLException("Driver not found", e);
}
// Note: Must assign connection to instance variable as well as returning it back to
// the caller
return con;
}

/**
* Closes connection to database.
*/
public void close()
{
System.out.println("Closing database connection.");
try {
if (con != null && !con.isClosed()) {
con.close();
System.out.println("Connection closed successfully.");
}
} catch (SQLException e) {
System.err.println("Error closing connection: " + e.getMessage());
}
}

/**
* Drops all tables from the database. Note: The database schema name will be dev.
*/
public void drop()
{
System.out.println("Dropping all the tables");
if (con == null) {
System.err.println("No database connection. Call connect() first.");
return;
}

try (Statement stmt = con.createStatement()) {
// Drop tables in correct order to handle foreign key dependencies
// Drop child tables first
String[] tables = {
"LINEITEM",
"ORDERS",
"PARTSUPP",
"CUSTOMER",
"SUPPLIER",
"PART",
"NATION",
"REGION"
};

for (String table : tables) {
String dropSQL = "DROP TABLE IF EXISTS dev." + table + " CASCADE";
stmt.execute(dropSQL);
System.out.println("Dropped table: dev." + table);
}

System.out.println("All tables dropped successfully.");
} catch (SQLException e) {
System.err.println("Error dropping tables: " + e.getMessage());
e.printStackTrace();
}
}

/**
* Creates the database dev and the tables.
*
* @throws SQLException
*             if a database error occurs
*/
public void create() throws SQLException
{
System.out.println("Creating Tables");
if (con == null) {
throw new SQLException("No database connection. Call connect() first.");
}

try (Statement stmt = con.createStatement()) {
// Create schema if not exists
stmt.execute("CREATE SCHEMA IF NOT EXISTS dev");
System.out.println("Schema 'dev' created or already exists.");

// Set search path to dev schema
stmt.execute("SET search_path TO dev");
System.out.println("Search path set to dev schema.");

// Read and execute the DDL file
File ddlFile = new File("DDL data/tpch_create.sql");
if (!ddlFile.exists()) {
throw new SQLException("DDL file not found: " + ddlFile.getAbsolutePath());
}

// Read the entire file
StringBuilder ddlContent = new StringBuilder();
try (BufferedReader reader = new BufferedReader(new FileReader(ddlFile))) {
String line;
while ((line = reader.readLine()) != null) {
// Skip DROP statements as we handle them separately
if (!line.trim().startsWith("DROP TABLE")) {
// Replace table names with dev schema prefix
line = line.replace("CREATE TABLE ", "CREATE TABLE dev.");
line = line.replace("CREATE TABLE dev.CASCADE", "CREATE TABLE CASCADE"); // Fix edge case
ddlContent.append(line).append("\n");
}
}
}

// Split by semicolons and execute each statement
String[] statements = ddlContent.toString().split(";");
for (String statement : statements) {
statement = statement.trim();
if (!statement.isEmpty() && !statement.startsWith("--")) {
stmt.execute(statement);
}
}

System.out.println("All tables created successfully in dev schema.");
} catch (IOException e) {
throw new SQLException("Error reading DDL file: " + e.getMessage(), e);
}
}

/**
* Adds the standard TPC-H data into the database. The DDL files are in the ddl folder.
* Hint: Files are designed so can read entire file as a string and execute it as one
* statement. May need to divide up into batches for large files.
*
* @throws SQLException
*             if a database error occurs
*/
public void insert() throws SQLException
{
System.out.println("Loading TPC-H Data");
if (con == null) {
throw new SQLException("No database connection. Call connect() first.");
}

// Insert in correct order to maintain referential integrity
String[] insertFiles = {
"DDL data/region.sql",
"DDL data/nation.sql",
"DDL data/supplier.sql",
"DDL data/part.sql",
"DDL data/customer.sql",
"DDL data/partsupp.sql",
"DDL data/orders.sql",
"DDL data/lineitem.sql"
};

try (Statement stmt = con.createStatement()) {
// Set search path to dev schema
stmt.execute("SET search_path TO dev");

for (String filePath : insertFiles) {
File file = new File(filePath);
if (!file.exists()) {
System.err.println("File not found: " + file.getAbsolutePath());
continue;
}

System.out.println("Loading data from: " + filePath);
String fileName = file.getName();

// Read entire file content
StringBuilder fileContent = new StringBuilder();
try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
String line;
while ((line = reader.readLine()) != null) {
fileContent.append(line).append("\n");
}
} catch (IOException e) {
throw new SQLException("Error reading file: " + filePath, e);
}

String content = fileContent.toString();

// Replace table names with dev schema prefix
content = content.replace("INSERT INTO ", "INSERT INTO dev.");

// For large files, process in batches
if (fileName.equals("lineitem.sql") || fileName.equals("orders.sql") || fileName.equals("customer.sql")) {
// Split into individual INSERT statements
String[] insertStatements = content.split("INSERT INTO");
int batchSize = 1000;
int batchCount = 0;
int totalInserted = 0;

for (int i = 1; i < insertStatements.length; i++) {
String insertStmt = "INSERT INTO" + insertStatements[i].trim();
if (!insertStmt.endsWith(";")) {
insertStmt += ";";
}

try {
stmt.execute(insertStmt);
totalInserted++;

if (++batchCount % batchSize == 0) {
System.out.println("Inserted " + totalInserted + " rows from " + fileName);
}
} catch (SQLException e) {
System.err.println("Error executing statement: " + e.getMessage());
// Continue with next statement
}
}

// All inserts committed automatically in auto-commit mode
System.out.println("Total inserted from " + fileName + ": " + totalInserted + " rows");
} else {
// For smaller files, execute all at once
String[] statements = content.split(";");
int executed = 0;
for (String statement : statements) {
statement = statement.trim();
if (!statement.isEmpty() && statement.toUpperCase().startsWith("INSERT")) {
try {
stmt.execute(statement);
executed++;
} catch (SQLException e) {
System.err.println("Error executing statement: " + e.getMessage());
// Continue with next statement
}
}
}
System.out.println("Inserted " + executed + " rows from " + fileName);
}
}

System.out.println("TPC-H data loading completed.");
}
}

/**
* Query returns the most recent top 10 orders with the total sale and the date of the
* order in `America`.
*
* @return ResultSet
* @throws SQLException
*             if an error occurs
*/
public ResultSet query1() throws SQLException
{
System.out.println("Executing query #1.");
if (con == null) {
throw new SQLException("No database connection. Call connect() first.");
}

String sql = "SELECT o.O_ORDERKEY, o.O_TOTALPRICE, o.O_ORDERDATE " +
"FROM dev.ORDERS o " +
"JOIN dev.CUSTOMER c ON o.O_CUSTKEY = c.C_CUSTKEY " +
"JOIN dev.NATION n ON c.C_NATIONKEY = n.N_NATIONKEY " +
"JOIN dev.REGION r ON n.N_REGIONKEY = r.R_REGIONKEY " +
"WHERE r.R_NAME = 'AMERICA' " +
"ORDER BY o.O_ORDERDATE DESC " +
"LIMIT 10";

Statement stmt = con.createStatement();
ResultSet rs = stmt.executeQuery(sql);

// Print results
System.out.println("\nQuery 1 Results:");
System.out.println(resultSetToString(rs, 10));

// Note: Statement and ResultSet should be closed by caller or use try-with-resources
return rs;
}

/**
* Query returns the customer key and the total price a customer spent in descending
* order, for all urgent orders that are not failed for all customers who are outside
* Europe belonging to the highest market segment.
*
* @return ResultSet
* @throws SQLException
*             if an error occurs
*/
public ResultSet query2() throws SQLException
{
System.out.println("Executing query #2.");
if (con == null) {
throw new SQLException("No database connection. Call connect() first.");
}

// First, find the largest market segment
String segmentSQL = "SELECT C_MKTSEGMENT " +
"FROM dev.CUSTOMER " +
"GROUP BY C_MKTSEGMENT " +
"ORDER BY COUNT(*) DESC " +
"LIMIT 1";

String largestSegment = null;
try (Statement stmt = con.createStatement();
ResultSet rs = stmt.executeQuery(segmentSQL)) {
if (rs.next()) {
largestSegment = rs.getString("C_MKTSEGMENT");
System.out.println("Largest market segment: " + largestSegment);
}
}

if (largestSegment == null) {
throw new SQLException("Could not determine largest market segment");
}

// Main query: urgent orders, not failed, outside Europe, largest market segment
String sql = "SELECT c.C_CUSTKEY, SUM(o.O_TOTALPRICE) AS total_spent " +
"FROM dev.ORDERS o " +
"JOIN dev.CUSTOMER c ON o.O_CUSTKEY = c.C_CUSTKEY " +
"JOIN dev.NATION n ON c.C_NATIONKEY = n.N_NATIONKEY " +
"JOIN dev.REGION r ON n.N_REGIONKEY = r.R_REGIONKEY " +
"WHERE o.O_ORDERPRIORITY LIKE '%URGENT%' " +
"AND o.O_ORDERSTATUS != 'F' " +
"AND r.R_NAME != 'EUROPE' " +
"AND c.C_MKTSEGMENT = '" + largestSegment + "' " +
"GROUP BY c.C_CUSTKEY " +
"ORDER BY total_spent DESC";

Statement stmt = con.createStatement();
ResultSet rs = stmt.executeQuery(sql);

// Print results
System.out.println("\nQuery 2 Results:");
System.out.println(resultSetToString(rs, 100));

return rs;
}

/**
* Query returns all the lineitems that was ordered within the six years from April 1st,
* 1997 and the orderpriority in ascending order.
*
* @return ResultSet
* @throws SQLException
*             if an error occurs
*/
public ResultSet query3() throws SQLException
{
System.out.println("Executing query #3.");
if (con == null) {
throw new SQLException("No database connection. Call connect() first.");
}

String sql = "SELECT o.O_ORDERPRIORITY, COUNT(*) AS line_item_count " +
"FROM dev.LINEITEM l " +
"JOIN dev.ORDERS o ON l.L_ORDERKEY = o.O_ORDERKEY " +
"WHERE o.O_ORDERDATE >= '1997-04-01' " +
"AND o.O_ORDERDATE < '2003-04-01' " +
"GROUP BY o.O_ORDERPRIORITY " +
"ORDER BY o.O_ORDERPRIORITY ASC";

Statement stmt = con.createStatement();
ResultSet rs = stmt.executeQuery(sql);

// Print results
System.out.println("\nQuery 3 Results:");
System.out.println(resultSetToString(rs, 100));

return rs;
}

/*
* Do not change anything below here.
*/
/**
* Converts a ResultSet to a string with a given number of rows displayed.
* Total rows are determined but only the first few are put into a string.
*
* @param rst
*            ResultSet
* @param maxrows
*            maximum number of rows to display
* @return String form of results
* @throws SQLException
*             if a database error occurs
*/
public static String resultSetToString(ResultSet rst, int maxrows) throws SQLException
{
StringBuffer buf = new StringBuffer(5000);
int rowCount = 0;
ResultSetMetaData meta = rst.getMetaData();

buf.append("Total columns: " + meta.getColumnCount());
buf.append('\n');
if (meta.getColumnCount() > 0)
buf.append(meta.getColumnName(1));
for (int j = 2; j <= meta.getColumnCount(); j++)
buf.append(", " + meta.getColumnName(j));
buf.append('\n');
while (rst.next())
{
if (rowCount < maxrows)
{
for (int j = 0; j < meta.getColumnCount(); j++)
{
Object obj = rst.getObject(j + 1);
buf.append(obj);
if (j != meta.getColumnCount() - 1)
buf.append(", ");
}
buf.append('\n');
}
rowCount++;
}
buf.append("Total results: " + rowCount);
return buf.toString();
}

/**
* Converts ResultSetMetaData into a string.
*
* @param meta
*            ResultSetMetaData
* @return string form of metadata
* @throws SQLException
*             if a database error occurs
*/
public static String resultSetMetaDataToString(ResultSetMetaData meta) throws SQLException
{
StringBuffer buf = new StringBuffer(5000);
buf.append(meta.getColumnName(1)+" ("+meta.getColumnLabel(1)+", "+meta.getColumnType(1)+"-"+meta.getColumnTypeName(1)+", "+meta.getColumnDisplaySize(1)+", "+meta.getPrecision(1)+", "+meta.getScale(1)+")");

for (int j = 2; j <= meta.getColumnCount(); j++)
buf.append(", "+meta.getColumnName(j)+" ("+meta.getColumnLabel(j)+", "+meta.getColumnType(j)+"-"+meta.getColumnTypeName(j)+", "+meta.getColumnDisplaySize(j)+", "+meta.getPrecision(j)+", "+meta.getScale(j)+")");
return buf.toString();
}
}

