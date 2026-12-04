# Salud Total – Sistema de Gestión Clínica (versión final para sustentación)

Backend: Java 17 + Spring Boot 3.2.4 · Frontend: Angular 17 · BD: SQL Server Express (`ClinicaDB`)
No se cambiaron versiones de librerías ni la cadena de conexión de `application.properties`.

---------------------------------------------------------------------
## 1. Cómo ponerlo en marcha (en este orden)

1. **SQL Server**: la instancia `localhost\SQLEXPRESS01` (puerto 1433) debe estar encendida.
   - NO es necesario volver a ejecutar el script: al iniciar, el backend agrega automáticamente a la
     tabla `facturacion` las columnas del comprobante (archivo `backend/src/main/resources/schema.sql`).
     No borra ni modifica tus datos.
   - Si prefieres hacerlo a mano: abre `database/migracion_facturacion.sql` en SSMS y ejecútalo.
   - Instalación desde cero (BORRA todo): `database/clinica_db.sql` (ya incluye las columnas nuevas).

2. **Backend**: abre la carpeta `backend` en VS Code → `ClinicaApplication.java` → **Run**.
   Espera el mensaje `Started ClinicaApplication`. (Swagger: http://localhost:8080/swagger-ui.html)

3. **Frontend**: en una terminal dentro de `frontend`:
   ```
   npm install        (solo la primera vez)
   npm start          (o: ng serve)
   ```
   Abre http://localhost:4200

4. **Importante**: si ya tenías sesión abierta en el navegador, presiona **Cerrar sesión** y vuelve a entrar
   (ahora el backend sí valida el token JWT).

### Usuarios de prueba
| Rol | Email | Contraseña |
|---|---|---|
| Administrador | admin@clinica.com | Admin123* |
| Médico | medico@clinica.com | Admin123* |
| Paciente | paciente@clinica.com | Admin123* |
| Pacientes / médicos nuevos | el email registrado | Clinica2024 (o la que se indique al crear el médico) |

---------------------------------------------------------------------
## 2. Qué se corrigió y qué se agregó (alineado al informe)

### Errores que congelaban/rompían la pantalla
- **Pacientes**: el formulario tenía campos `nombreCompleto` y `email` en el HTML que no existían en el
  FormGroup → Angular lanzaba error y los botones dejaban de responder. Corregido + validaciones.
- **Citas**: las fechas usaban el idioma `'es'` sin registrarlo → error en consola y la tarjeta no se
  mostraba completa. Ahora se registra `es-PE` en `app.config.ts` (fechas "dic.", "jueves").
- **Médicos**: "Nuevo Médico" solo pedía especialidad/colegio y el backend fallaba porque el médico
  necesita una cuenta de usuario. Ahora pide nombre, email, especialidad, colegio, teléfono y
  contraseña, y crea el usuario con rol MEDICO.
- Todas las llamadas al backend manejan errores: se muestra un aviso claro (toast o alerta en el modal)
  en vez de quedarse cargando. Si el backend está apagado, se indica.
- Botones con "cargando…" para evitar doble registro.

### RF07 / HU05 – Control de solapamientos (Mejora 1)
- `backend/.../service/CitaService.java`: antes de guardar o reprogramar verifica que el profesional
  (y el paciente) no tengan otra cita **Agendada/Asistió** cuyo horario se cruce
  (regla: inicioA < finB y inicioB < finA). Si se cruza responde **409** con el detalle.
- Endpoint `GET /api/citas/disponibilidad`: el formulario consulta en vivo mientras eliges
  profesional/fecha/duración y muestra **"Cruce de horario detectado"** con la cita que choca, bloquea el
  botón "Agendar" y ofrece **"Usar siguiente horario libre"**.
- Valida además: fecha pasada, horario de atención 07:00–21:00 y duración 15–240 min.
- Cancelar o marcar "No se presentó" libera el horario.

### RF08 / RF09 / RF10 / RF11 – Citas
- Vista **Lista** (filtros por estado, profesional, periodo y texto) y **Agenda semanal**.
- **Reprogramar** (lápiz) con la misma validación de cruces.
- **Historial de citas** por paciente (botón reloj en Pacientes).
- El médico que inicia sesión ve **solo su agenda**; el paciente solo sus citas.

### Entregable 4 – Facturación (RF12, RF13, RF14, HU09, HU10)
- Usa la tabla `facturacion` de tu script (estados Pendiente/Pagado/Anulado) + columnas del comprobante.
- Flujo real de caja: elegir la **cita** → Boleta (DNI) o Factura (RUC + razón social) → importe con
  **IGV 18 %** desglosado → cobrar ahora (Efectivo con **vuelto**, Tarjeta, Yape/Plin, Transferencia) o
  dejar **Pendiente**.
- Numeración correlativa **B001-00000001 / F001-00000001**.
- Una cita no puede cobrarse dos veces (error < 1 %). Los comprobantes no se borran: se **anulan** con motivo.
- **Comprobante tipo ticket** imprimible (monto en letras). Marcado como simulación académica.
- Historial con filtros por paciente, estado, tipo y rango de fechas + arqueo por método de pago.
- Botón **"Cobrar"** en cada cita (lleva directo a Facturación con la cita seleccionada).

### RF15 / RF16 – Dashboard (Mejora 2)
- Indicadores calculados en el momento desde la BD: pacientes, médicos, citas de hoy, pendientes,
  citas por estado, **recaudado hoy/mes, por cobrar, comprobantes del día**, gráfico de ingresos de 7 días
  y agenda de hoy.
- Se **actualiza solo cada 30 segundos**, al entrar a la página y con el botón "Actualizar".

### RF01 / RF02 / RNF01 / RNF02 – Seguridad
- El filtro JWT ahora sí está activo (antes estaba creado pero no registrado) y los permisos por rol
  (`@PreAuthorize`) funcionan. El menú se muestra según el rol.
- El hash de la contraseña ya no se envía al frontend.
- Errores del backend devueltos como JSON con mensaje en español (`exception/GlobalExceptionHandler.java`).

---------------------------------------------------------------------
## 3. Guion sugerido para la demostración
1. Login como admin → Dashboard (anotar los números).
2. Pacientes → Nuevo Paciente → registrar. (Probar documento repetido → muestra aviso.)
3. Médicos → Nuevo Médico → registrar un terapeuta.
4. Citas → Nueva Cita a las 10:00 (45 min) → Agendar.
5. Nueva Cita, mismo profesional a las 10:30 → aparece **"Cruce de horario detectado"** y el botón se
   bloquea → "Usar siguiente horario libre" → Agendar. (RF07)
6. Agenda semanal → ver ambas citas.
7. En la cita → **Cobrar** → Boleta, efectivo S/ 100 → vuelto → **Emitir** → Imprimir ticket.
8. Dashboard → los contadores y la recaudación cambiaron. (RF16)
9. Cerrar sesión → entrar como medico@clinica.com → solo ve su agenda y no ve Facturación. (RF02/RF11)

---------------------------------------------------------------------
## 4. Archivos modificados / nuevos
Backend (`backend/src/main/java/com/clinica/`):
- config/SecurityConfig.java · security/JwtAuthFilter.java · entity/Usuario.java (oculta hash)
- controller/CitaController, MedicoController, PacienteController, DashboardController (modificados)
- controller/FacturaController, EspecialidadController (nuevos)
- service/CitaService, FacturaService (nuevos) · exception/* (nuevos)
- entity/Factura (nuevo) · repository/FacturaRepository (nuevo) y demás repositorios ampliados
- dto/CitaRequest, FacturaRequest, CobroRequest, MedicoRequest (nuevos/completados)
- resources/schema.sql (nuevo) · resources/application.properties (solo se AGREGARON 3 líneas al final)

Frontend (`frontend/src/`):
- app/app.config.ts (idioma es-PE) · app/app.routes.ts · styles.css
- core/services/api.service.ts, notificacion.service.ts (nuevo) · core/utils/utils.ts (nuevo)
- core/interceptors/jwt.interceptor.ts · shared/models/index.ts · shared/components/layout/*
- features/dashboard, pacientes, citas, medicos, facturacion (reescritos)
