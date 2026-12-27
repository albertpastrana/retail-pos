# Retail POS 3.6.1

**Abre Reposición sin bloqueos y mantén visible el filtro seleccionado.**

Retail POS 3.6.1 corrige un error recursivo del layout de Swing que podía bloquear Reposición / Pedidos de clientes con un StackOverflowError. Los filtros de estado seleccionados siguen visibles al abrir la pantalla o cambiar su tamaño.

## Incluye las mejoras de la 3.6.0

La release 3.6.0 no se publicó. Si actualizas desde la 3.5.0, también tendrás:

- Cuentas integradas en Clientes: saldos, movimientos, extractos actualizados, cobros y devoluciones, pagos combinados con vales del TPV y vuelta a la misma venta.
- Pasar al ticket para pedidos de clientes recibidos, en modo de venta Estándar/compartido y con permisos de Venta y Reposición.
- Pedidos de clientes coincidentes durante la revisión de recepciones, un mensaje compartido de WhatsApp configurable y registro explícito de avisos independiente de la entrega. Abrir WhatsApp no envía automáticamente ni marca el pedido como avisado.
- Reposición activa separada del historial, búsquedas de texto conservadas y notas/nombres de clientes opcionales en las exportaciones, desmarcados por defecto.
- Búsqueda y creación de clientes más fácil, acciones de clientes y cancelación más claras, edición manual de familias de producto, exclusiones de estadísticas y correcciones de los avisos de códigos de barras.
- Renderizado Java2D Metal desactivado en macOS para evitar problemas de visualización.

La entrada 3.6.0 del historial incluido describe estos flujos con más detalle.

## Precauciones de actualización

Haz una copia de seguridad de la base de datos de la tienda antes de actualizar. Desde la 3.5.0 se aplican automáticamente **V66** (exclusión de estadísticas de producto) y **V67** (datos de los avisos de pedidos de clientes). No hay migraciones adicionales respecto a la 3.6.0.

Actualiza todas las cajas que comparten la cola de ventas antes de utilizar la recogida de pedidos. Los pedidos quedan entregados al pasarlos al ticket, no al cobrar; eliminar líneas o cancelar la venta no los vuelve a abrir. Los productos no resueltos se deben añadir manualmente y llevan recordatorios guardados.

Antes de volver a una versión anterior, resuelve todos los borradores de recogida vacíos y todas las recogidas con recordatorios de entrada manual: las versiones antiguas no pueden mostrar esos traspasos. No mezcles versiones en este flujo ni uses una aplicación antigua con la base de datos actualizada sin un plan de restauración probado.
