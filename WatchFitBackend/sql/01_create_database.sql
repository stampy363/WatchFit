/* Run once in SSMS as a SQL Server administrator on the college SQL host. */
IF DB_ID(N'WatchFitDb') IS NULL
BEGIN
    CREATE DATABASE [WatchFitDb];
END;
GO
