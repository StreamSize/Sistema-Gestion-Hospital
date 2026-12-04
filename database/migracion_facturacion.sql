-- ============================================================
-- MIGRACIÓN (OPCIONAL) - Módulo de Facturación
-- Ejecutar en SSMS sobre la base de datos EXISTENTE (no borra datos).
-- Nota: el backend ya hace esto solo al iniciar (src/main/resources/schema.sql).
-- ============================================================
USE ClinicaDB;
GO

IF COL_LENGTH('facturacion', 'tipo_comprobante') IS NULL
    ALTER TABLE facturacion ADD
        tipo_comprobante  VARCHAR(10)   NULL,
        serie             VARCHAR(4)    NULL,
        numero            INT           NULL,
        subtotal          DECIMAL(10,2) NULL,
        igv               DECIMAL(10,2) NULL,
        metodo_pago       VARCHAR(20)   NULL,
        monto_recibido    DECIMAL(10,2) NULL,
        vuelto            DECIMAL(10,2) NULL,
        documento_cliente VARCHAR(11)   NULL,
        razon_social      VARCHAR(150)  NULL,
        fecha_pago        DATETIME      NULL,
        motivo_anulacion  VARCHAR(250)  NULL,
        usuario_registro  VARCHAR(150)  NULL;
GO

IF NOT EXISTS (SELECT 1 FROM especialidades WHERE nombre = N'Medicina Física y Rehabilitación') INSERT INTO especialidades (nombre) VALUES (N'Medicina Física y Rehabilitación');
IF NOT EXISTS (SELECT 1 FROM especialidades WHERE nombre = N'Terapia Física')       INSERT INTO especialidades (nombre) VALUES (N'Terapia Física');
IF NOT EXISTS (SELECT 1 FROM especialidades WHERE nombre = N'Terapia Ocupacional')  INSERT INTO especialidades (nombre) VALUES (N'Terapia Ocupacional');
IF NOT EXISTS (SELECT 1 FROM especialidades WHERE nombre = N'Terapia de Lenguaje')  INSERT INTO especialidades (nombre) VALUES (N'Terapia de Lenguaje');
IF NOT EXISTS (SELECT 1 FROM especialidades WHERE nombre = N'Psicología')           INSERT INTO especialidades (nombre) VALUES (N'Psicología');
GO

PRINT 'Migración de facturación aplicada.';
GO
