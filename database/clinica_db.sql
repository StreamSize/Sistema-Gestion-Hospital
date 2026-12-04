-- ============================================================
-- SISTEMA DE GESTIÓN CLÍNICA - SQL Server
-- Curso: Soluciones Web y Aplicaciones Distribuidas
-- ============================================================

USE master;
GO

IF EXISTS (SELECT name FROM sys.databases WHERE name = 'ClinicaDB')
    DROP DATABASE ClinicaDB;
GO

CREATE DATABASE ClinicaDB;
GO

USE ClinicaDB;
GO

-- ============================================================
-- TABLA: roles
-- ============================================================
CREATE TABLE roles (
    id          INT PRIMARY KEY IDENTITY(1,1),
    nombre      VARCHAR(50) NOT NULL UNIQUE,
    descripcion VARCHAR(200)
);
GO

-- ============================================================
-- TABLA: usuarios
-- ============================================================
CREATE TABLE usuarios (
    id               INT PRIMARY KEY IDENTITY(1,1),
    nombre_completo  VARCHAR(150) NOT NULL,
    email            VARCHAR(150) NOT NULL UNIQUE,
    password_hash    VARCHAR(255) NOT NULL,
    rol_id           INT NOT NULL,
    activo           BIT DEFAULT 1,
    created_at       DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (rol_id) REFERENCES roles(id)
);
GO

-- ============================================================
-- TABLA: especialidades
-- ============================================================
CREATE TABLE especialidades (
    id      INT PRIMARY KEY IDENTITY(1,1),
    nombre  VARCHAR(100) NOT NULL UNIQUE
);
GO

-- ============================================================
-- TABLA: medicos (extiende usuario)
-- ============================================================
CREATE TABLE medicos (
    id              INT PRIMARY KEY IDENTITY(1,1),
    usuario_id      INT NOT NULL UNIQUE,
    especialidad_id INT NOT NULL,
    numero_colegio  VARCHAR(50) NOT NULL,
    telefono        VARCHAR(20),
    FOREIGN KEY (usuario_id)      REFERENCES usuarios(id),
    FOREIGN KEY (especialidad_id) REFERENCES especialidades(id)
);
GO

-- ============================================================
-- TABLA: pacientes (extiende usuario)
-- ============================================================
CREATE TABLE pacientes (
    id                   INT PRIMARY KEY IDENTITY(1,1),
    usuario_id           INT NOT NULL UNIQUE,
    documento_identidad  VARCHAR(20) NOT NULL UNIQUE,
    fecha_nacimiento     DATE NOT NULL,
    sexo                 VARCHAR(10) CHECK (sexo IN ('Masculino','Femenino','Otro')),
    grupo_sanguineo      VARCHAR(5),
    telefono             VARCHAR(20),
    direccion            VARCHAR(250),
    alergias_conocidas   VARCHAR(500),
    historial_resumen    VARCHAR(1000),
    FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
);
GO

-- ============================================================
-- TABLA: citas
-- ============================================================
CREATE TABLE citas (
    id              INT PRIMARY KEY IDENTITY(1,1),
    paciente_id     INT NOT NULL,
    medico_id       INT NOT NULL,
    fecha_hora      DATETIME NOT NULL,
    duracion_min    INT DEFAULT 30,
    estado          VARCHAR(20) DEFAULT 'Agendada'
                    CHECK (estado IN ('Agendada','Asistió','Cancelada','No Se Presentó')),
    motivo_consulta VARCHAR(500),
    created_at      DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (paciente_id) REFERENCES pacientes(id),
    FOREIGN KEY (medico_id)   REFERENCES medicos(id)
);
GO

-- ============================================================
-- TABLA: consultas
-- ============================================================
CREATE TABLE consultas (
    id              INT PRIMARY KEY IDENTITY(1,1),
    cita_id         INT NOT NULL UNIQUE,
    diagnostico     VARCHAR(1000) NOT NULL,
    tratamiento     VARCHAR(1000),
    observaciones   VARCHAR(500),
    fecha_consulta  DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (cita_id) REFERENCES citas(id)
);
GO

-- ============================================================
-- TABLA: examenes
-- ============================================================
CREATE TABLE examenes (
    id              INT PRIMARY KEY IDENTITY(1,1),
    paciente_id     INT NOT NULL,
    medico_id       INT NOT NULL,
    tipo_examen     VARCHAR(100) NOT NULL,
    descripcion     VARCHAR(500),
    resultado       VARCHAR(1000),
    fecha_solicitud DATETIME DEFAULT GETDATE(),
    fecha_resultado DATETIME,
    estado          VARCHAR(20) DEFAULT 'Pendiente'
                    CHECK (estado IN ('Pendiente','En Proceso','Completado')),
    FOREIGN KEY (paciente_id) REFERENCES pacientes(id),
    FOREIGN KEY (medico_id)   REFERENCES medicos(id)
);
GO

-- ============================================================
-- TABLA: facturacion
-- ============================================================
CREATE TABLE facturacion (
    id                INT PRIMARY KEY IDENTITY(1,1),
    paciente_id       INT NOT NULL,
    cita_id           INT,
    monto             DECIMAL(10,2) NOT NULL,          -- total (incluye IGV)
    estado            VARCHAR(20) DEFAULT 'Pendiente'
                      CHECK (estado IN ('Pendiente','Pagado','Anulado')),
    descripcion       VARCHAR(300),                    -- concepto
    fecha_emision     DATETIME DEFAULT GETDATE(),
    -- Columnas del comprobante (Entregable 4 - Facturación)
    tipo_comprobante  VARCHAR(10),                     -- BOLETA / FACTURA
    serie             VARCHAR(4),                      -- B001 / F001
    numero            INT,                             -- correlativo
    subtotal          DECIMAL(10,2),                   -- op. gravada
    igv               DECIMAL(10,2),                   -- 18 %
    metodo_pago       VARCHAR(20),                     -- Efectivo / Tarjeta / Yape/Plin / Transferencia
    monto_recibido    DECIMAL(10,2),
    vuelto            DECIMAL(10,2),
    documento_cliente VARCHAR(11),                     -- DNI o RUC
    razon_social      VARCHAR(150),
    fecha_pago        DATETIME,
    motivo_anulacion  VARCHAR(250),
    usuario_registro  VARCHAR(150),
    FOREIGN KEY (paciente_id) REFERENCES pacientes(id),
    FOREIGN KEY (cita_id)     REFERENCES citas(id)
);
GO

-- ============================================================
-- DATOS INICIALES
-- ============================================================
INSERT INTO roles (nombre, descripcion) VALUES
('ADMIN',    'Administrador del sistema con acceso total'),
('MEDICO',   'Profesional de salud'),
('PACIENTE', 'Paciente registrado en la clínica');

INSERT INTO especialidades (nombre) VALUES
('Medicina General'),
('Cardiología'),
('Dermatología'),
('Pediatría'),
('Neurología'),
('Traumatología'),
('Medicina Física y Rehabilitación'),
('Terapia Física'),
('Terapia Ocupacional'),
('Terapia de Lenguaje'),
('Psicología');

-- Contraseña: Admin123* (BCrypt hash de ejemplo)
INSERT INTO usuarios (nombre_completo, email, password_hash, rol_id) VALUES
('Administrador Sistema', 'admin@clinica.com',
 '$2a$10$xn3LI/AjqicFYZFruSwve.681477XaVNaUQbr1gioaWPn4t1KbdG2', 1),
('Dr. Carlos Ruiz', 'medico@clinica.com',
 '$2a$10$xn3LI/AjqicFYZFruSwve.681477XaVNaUQbr1gioaWPn4t1KbdG2', 2),
('Ana García López', 'paciente@clinica.com',
 '$2a$10$xn3LI/AjqicFYZFruSwve.681477XaVNaUQbr1gioaWPn4t1KbdG2', 3);

INSERT INTO medicos (usuario_id, especialidad_id, numero_colegio, telefono) VALUES
(2, 7, 'CMP-12345', '987654321');   -- 7 = Medicina Física y Rehabilitación

INSERT INTO pacientes (usuario_id, documento_identidad, fecha_nacimiento, sexo,
                       grupo_sanguineo, telefono, direccion) VALUES
(3, '45678912C', '1991-03-15', 'Femenino', 'O+', '612345678', 'Av. Principal 123');
GO

PRINT 'Base de datos ClinicaDB creada exitosamente.';
GO
