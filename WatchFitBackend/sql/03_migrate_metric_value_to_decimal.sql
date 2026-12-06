/* Optional migration for an existing SQL Server database created by an old Double/FLOAT model.
   Run in SSMS as a database owner/administrator if health_metrics.metric_value is SQL FLOAT.
   The current WatchFit entity maps this field to DECIMAL(20,6) through BigDecimal.
*/
USE [WatchFitDb];
GO

IF OBJECT_ID(N'dbo.health_metrics', N'U') IS NOT NULL
BEGIN
    DECLARE @typeName sysname;
    SELECT @typeName = TYPE_NAME(c.user_type_id)
    FROM sys.columns c
    WHERE c.object_id = OBJECT_ID(N'dbo.health_metrics')
      AND c.name = N'metric_value';

    IF @typeName IN (N'float', N'real')
    BEGIN
        ALTER TABLE dbo.health_metrics
        ALTER COLUMN metric_value DECIMAL(20,6) NOT NULL;
        PRINT 'metric_value changed to DECIMAL(20,6).';
    END
    ELSE
    BEGIN
        PRINT 'No migration needed; metric_value type is ' + COALESCE(@typeName, N'not found') + N'.';
    END
END
ELSE
BEGIN
    PRINT 'health_metrics does not exist yet; Hibernate will create it on first API startup.';
END;
GO
