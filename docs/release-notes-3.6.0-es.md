# Retail POS 3.6.0

**Gestiona las cuentas de clientes, la recogida de pedidos y los avisos de llegada en un mismo flujo.**

Retail POS 3.6.0 integra las cuentas en Clientes, pasa los pedidos recibidos a la venta y ayuda a revisar y avisar a los clientes cuando llega mercancía.

## Cobra y gestiona devoluciones desde la cuenta

Abre la pestaña Cuenta en Clientes para ver el saldo, el límite de crédito y los movimientos, imprimir un extracto actualizado y cobrar o devolver artículos sin encadenar diálogos. Los cobros permiten combinar formas de pago, incluidos los vales emitidos por el TPV. Desde Venta puedes abrir la cuenta del cliente asignado y volver a la misma venta sin perder su contenido.

La búsqueda de clientes también traslada el teléfono buscado a la creación de una clienta nueva. Las acciones de clientes y los botones de cancelación tienen un orden más claro y coherente.

## Pasa los pedidos recibidos al ticket

Utiliza Pasar al ticket en la ficha del cliente para trasladar los pedidos recibidos pendientes de recogida a una venta con el cliente asignado. Si la venta actual no tiene cliente, conserva sus líneas; si ya lo tiene, se mantiene separada. Se requiere el modo de venta Estándar/compartido y permisos de Venta y Reposición.

Los pedidos quedan entregados al transferirlos, no al cobrar: eliminar líneas o cancelar la venta no los vuelve a abrir. Si no se puede resolver un producto, se muestra un aviso y se guarda un recordatorio para añadirlo manualmente, sin inventar su precio.

## Revisa las llegadas y avisa a los clientes

La revisión de una recepción de mercancía muestra los pedidos de clientes coincidentes antes de confirmar. Puedes abrir WhatsApp con un mensaje compartido editable en Configuración y marcar explícitamente como avisados los pedidos cubiertos. La confirmación guarda conjuntamente el stock, el estado recibido y los avisos seleccionados; cancelar no guarda ninguno de esos cambios.

Abrir WhatsApp no envía ningún mensaje automáticamente ni marca el pedido como avisado. El aviso es independiente de la entrega, registra el operador y la hora y dispone de un filtro de pendientes de avisar. La recepción manual de un pedido de cliente también ofrece WhatsApp.

## Mantén clara la reposición y los datos de producto

- Separa la reposición activa del historial completado y conserva la búsqueda de texto al cambiar de estado.
- Incluye opcionalmente notas y nombres de clientes en las exportaciones de reposición impresas, de texto y de WhatsApp. Ambas opciones empiezan desmarcadas; revisa la vista previa antes de compartir.
- Edita manualmente la familia de un producto y conserva los vaciados explícitos.
- Excluye productos seleccionados de las estadísticas de venta por producto, también en periodos históricos, sin alterar tickets, stock, pagos ni totales globales de ventas.
- Mantén el aviso de código desconocido debajo del campo de entrada y ofrece la búsqueda alternativa en el catálogo solo cuando coincide el código de barras.
- Desactiva el renderizado Java2D Metal en macOS para evitar problemas de visualización.

## Actualización desde la 3.5.0

Haz una copia de seguridad de la base de datos de la tienda antes de actualizar. Esta versión aplica automáticamente las migraciones **V66** (exclusión de estadísticas de producto) y **V67** (datos de los avisos de pedidos de clientes).

Actualiza todas las cajas que comparten la cola de ventas antes de utilizar el nuevo flujo de recogida. Antes de volver a una versión anterior, resuelve todos los borradores de recogida vacíos y todas las recogidas con recordatorios de entrada manual: las versiones antiguas no pueden mostrar esos traspasos. No mezcles versiones en este flujo ni asumas que una aplicación antigua puede usar la base de datos actualizada sin un plan de restauración probado.
