# KarooCockpit — Especificación de Iteración 1

## Objetivo
Reemplazar la página actual de ejecución de workouts y salidas libres en **Hammerhead Karoo 3** por un único campo gráfico a **pantalla completa (100%)** (`cockpit-main`), conservando el **player nativo de Karoo OS** y su cajón de workouts para cualquier origen de entrenamiento (TrainerRoad, Intervals.icu, TrainingPeaks, biblioteca del dispositivo, etc.), sin cuentas externas ni importación de archivos en esta iteración.

---

## Alcance de la Iteración 1

### 1. Formato y adaptabilidad
- **Campo único a pantalla completa (`cockpit-main`)** optimizado para el slot `480×740` (respetando el cap IPC de `420×700` px y refresco máx. de 1 Hz de `karoo-ext`).
- Fallbacks seguros para vista previa del editor de páginas de Karoo (`config.preview == true`, sin listeners ni overlays táctiles) y tamaños reducidos (`HALF_PAGE`, `SINGLE_WIDE`, `SINGLE_COMPACT`).
- Soporte de tema **Light / Dark / Auto** siguiendo el modo Día/Noche de Karoo OS (usando un único `RemoteViews` con `setIcon` Day/Night en API 31+).

### 2. Normal Mode (sin workout activo)
- **Dial semicircular grande de Potencia 3s** (`TYPE_3S_AVERAGE_POWER_ID`):
  - Arco de 5 o 7 zonas absolutas leídas desde `UserProfile.powerZones` del dispositivo.
  - Lectura central grande + pill con la zona actual (ej. `Z3 TEMPO`).
- **2 filas × 3 tiles (6 métricas fijas):**
  - **Fila 1:** `LAP AVG POWER` · `3S CADENCE` · `HEART RATE`
  - **Fila 2:** `LAP NP` · `SPEED` · `LAP TIME`
- Fondos de color completos según zonas de Karoo (`UserProfile`) para potencia/FC y banda configurable para cadencia (default verde `80–95 rpm`, amarillo `70–79` / `96–105`, rojo resto > 0; `0 rpm` neutral; sensor ausente `—`).

### 3. Workout Mode (player nativo de Karoo OS)
Detección automática al iniciar/cargar un workout en el Karoo, volviendo a Normal Mode al finalizar o quitar el workout.

- **Barra superior:**
  - `STEP X / N` (`WORKOUT_CURRENT_STEP` / `WORKOUT_STEP_COUNT`).
  - Countdown grande `INT REM` (`WORKOUT_TIME_TO_STEP_FINISH`).
  - Barra de progreso horizontal del paso (oculta cuando el paso es abierto o de duración desconocida, ej. `Until LAP`).
- **Dial semicircular grande de Target (5 segmentos: rojo / ámbar / verde / ámbar / rojo):**
  - **Cambio automático Power vs. HR** según el target primario activo del paso (`WORKOUT_PRIMARY_TARGET` / `WORKOUT_TARGET_TYPE`).
  - **Banda target:** usa el rango explícito `[min, max]` cuando el workout lo provee; si es un target único, aplica tolerancia configurable (default `±10 W` para potencia, `±5 bpm` para frecuencia cardíaca).
  - **Banda ámbar:** siempre utiliza `1×` la tolerancia configurada por fuera de cada borde `[min, max]` (nunca proporcional al ancho del rango explícito).
  - **Guard de recuperación:** cuando un target explícito de potencia tiene `min <= 5 W` (ej. `1–96 W`), `0 W` no se marca como `LOW`.
  - **Soporte de rampas y scaling:** refleja la rampa activa y el factor de dificultad (`WORKOUT_DIFFICULTY`).
  - **Pérdida de sensor:** no cambia la métrica prescripta ni oculta el target; muestra `"— W"` / `"Power unavailable"` (o equivalente en bpm) manteniendo countdown y estado.
- **2 filas × 3 tiles (6 métricas):**
  - **Fila 1:**
    1. `STEP AVG POWER` (o `STEP AVG HR` cuando el target primario es FC), evaluado contra el target del paso.
    2. `3S CADENCE` (usa target explícito de cadencia del paso si existe con tolerancia configurable default `±5 rpm`, sino la banda configurable `80–95 rpm`).
    3. `HEART RATE` (en workouts de potencia), `3S POWER` (en workouts de FC con potenciómetro disponible), o `SPEED` (en workouts de FC sin fuente de watts).
  - **Fila 2:**
    1. `WORKOUT LEFT` (`WORKOUT_REMAINING_TIME`).
    2. `LAP NP` (`NORMALIZED_POWER_LAP`).
    3. `SPEED` (o `LAP TIME` cuando `SPEED` sube a la Fila 1).
- **Fuera de Iteración 1 en Workout Mode:** tarjeta `NEXT`, gráfico del perfil completo del workout, botones `Skip`/`Continue` dentro del campo y lista de pasos propia. Se conserva el cajón nativo de Karoo OS y los botones físicos para avanzar/retroceder pasos.

### 4. Configuración (`MainActivity`)
- Tolerancias configurables: Potencia (`±10 W`), HR (`±5 bpm`), Cadencia target (`±5 rpm`).
- Banda óptima de cadencia libre (default `80–95 rpm`).
- Preferencia de tema (`Auto`, `Light`, `Dark`).
- Botón explícito de retorno (`←`) y vista previa estática.

---

## Fase 0 — Probe de Streams en Karoo 3 (previo al renderer de producción)
Antes de cerrar el parser de estado y el renderer final, validar en el Karoo 3 real mediante un campo de diagnóstico:
1. Valores exactos y unidades emitidos por los 10 `DataType` de workout de `karoo-ext 1.1.9` (`WORKOUT_PRIMARY_TARGET`, `WORKOUT_SECONDARY_TARGET`, `WORKOUT_POWER_TARGET`, `WORKOUT_CADENCE_TARGET`, `WORKOUT_HEART_RATE_TARGET`, `WORKOUT_REMAINING_INTERVAL_DURATION`, `WORKOUT_REMAINING_TOTAL_DURATION`, `WORKOUT_INTERVAL_COUNT`, `WORKOUT_PRIMARY_TARGET_OUTPUT_VALUE`, `WORKOUT_SECONDARY_TARGET_OUTPUT_VALUE`).
2. Comportamiento ante target único, rango explícito, rampa, paso `Until LAP`, escala de dificultad (`%`), pausa y laps manuales.
3. Confiabilidad de `WORKOUT_TARGET_OUTPUT_AVG_VALUE` frente a acumulador propio por paso.
4. Viabilidad de recibir `DataType.dataTypeId("wprime-id", "wprime")` / `"wprime-kj"` cross-extension (para Iteración 2).

---

## Diferido a Iteración 2+
- Integración de **W′ Balance** (vía stream SDK o broadcast de la extensión W′).
- Configuración de orden/selección de tiles en Normal y Workout Mode.
- Eventual soporte opcional de plan completo (perfil + `NEXT` + lista de pasos con salto/retroceso) solo si se decide agregar una fuente de plan externa.
