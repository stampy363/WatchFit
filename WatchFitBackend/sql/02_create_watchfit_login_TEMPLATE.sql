/*
  Run once in SSMS as a SQL Server administrator.
  Replace the password placeholder before execution.
  The API launcher will ask for the same SQL login/password at startup.
*/
USE [master];
GO

IF NOT EXISTS (SELECT 1 FROM sys.sql_logins WHERE name = N'watchfit_app')
BEGIN
    CREATE LOGIN [watchfit_app]
    WITH PASSWORD = N'REPLACE_WITH_A_LONG_RANDOM_PASSWORD',
         CHECK_POLICY = ON,
         CHECK_EXPIRATION = OFF;
END;
GO

USE [WatchFitDb];
GO

IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'watchfit_app')
BEGIN
    CREATE USER [watchfit_app] FOR LOGIN [watchfit_app];
END;
GO

ALTER ROLE [db_datareader] ADD MEMBER [watchfit_app];
ALTER ROLE [db_datawriter] ADD MEMBER [watchfit_app];
ALTER ROLE [db_ddladmin] ADD MEMBER [watchfit_app];
GO
