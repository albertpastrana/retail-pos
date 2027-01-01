# Retail POS 3.8.0

**Gestiona cantidades de pedidos, liquida un ticket concreto de la cuenta y combina pagos con tarjeta.**

Retail POS 3.8.0 mejora la reposición, la recepción de mercancía, las cuentas de clientes y la gestión de tickets, con iconos y diálogos compartidos más claros.

## Cantidades y pedidos de clientes durante la recepción

Las reposiciones de tienda y los pedidos de clientes tienen cantidades enteras positivas; las solicitudes existentes pasan a tener una unidad. Las cantidades aparecen en las listas, los detalles, la recepción y los tickets de recogida. Las exportaciones a proveedores suman las solicitudes del mismo producto exacto del catálogo; los productos manuales y las exportaciones con detalles internos siguen separados.

Al escanear o seleccionar productos recibidos, los indicadores de pedido y los detalles de cliente, nota y cantidad ayudan a separar la mercancía antes de la revisión final. Escanear no reserva stock, no cambia estados, no envía mensajes ni marca clientes como avisados.

La recepción cubre cantidades completas: primero los pedidos de clientes (pedidos, después pendientes, los más antiguos primero dentro de cada estado) y después las reposiciones pedidas de tienda con las unidades restantes. Las solicitudes que no caben siguen abiertas; no se acumulan cantidades parciales de una solicitud entre recepciones. El stock solo varía según las unidades realmente recibidas.

En Administración también puedes cambiar el estado de varias reposiciones con una única acción confirmada. Se actualiza todo el lote o no se modifica ninguna; para entregarlas, todas deben estar recibidas y tener cliente. Esta acción de estado no mueve stock ni envía avisos.

## Cobra o devuelve un ticket concreto de la cuenta

Elige una venta pendiente antes de cobrar o devolver desde la cuenta de un cliente. Si solo queda una, se abre directamente. Los cobros totales, parciales o combinados y las devoluciones solo afectan a esa venta; si la devolución supera su pendiente, se devuelve el exceso en lugar de reducir otra venta.

Las asignaciones se guardan por ticket. La migración conserva el reparto anterior de devoluciones vinculadas y antigüedad, sin reescribir tickets ni la deuda global. Los recibos de cobro identifican la venta elegida; no se pueden editar ni eliminar ventas con asignaciones dependientes hasta revertir esos movimientos.

## Combina pagos con tarjeta y busca tickets en la misma pantalla

- Introduce un importe menor con tarjeta y completa la venta con efectivo u otra tarjeta. El terminal externo sigue siendo manual: registra solo pagos ya completados allí. Las devoluciones íntegras con tarjeta mantienen el comportamiento anterior.
- Busca en todo el historial desde un único campo por número de ticket, cliente, vendedor, nombre de producto, referencia o código de barras. Los filtros opcionales de fechas, importe y venta/devolución están junto a la vista previa. La búsqueda de texto muestra Ventas por defecto; elige Devoluciones/Todos para incluir devoluciones, o escanea el código de un ticket de devolución.
- Las acciones del ticket quedan desactivadas mientras la búsqueda está pendiente o ha fallado, para evitar operar sobre una selección antigua. La navegación de edición de ventas pasa a llamarse Gestión de tickets.

## Correcciones y mejoras de interfaz

- Añadir, editar o eliminar líneas de una venta de recogida actualiza inmediatamente impuestos y totales.
- Duplicar un producto deja vacío el código de barras principal, sin modificar el producto original.
- Los iconos SVG compartidos se adaptan al tema y el fondo oscurecido de los diálogos modales ayuda a distinguir la acción activa. Los botones de días del calendario conservan el tamaño natural del texto.
- La plantilla fuente del recibo de cierre incluye el efectivo esperado. Esta versión no actualiza automáticamente las plantillas de impresión ya guardadas en la base de datos.

## Actualización desde la 3.7.0

**Haz una copia de seguridad de la base de datos, detén todas las cajas y actualízalas conjuntamente antes de reanudar las operaciones de cuentas. No mezcles versiones antiguas y nuevas que escriban en la cuenta.**

Se aplican automáticamente **V68** (cantidades, las filas existentes pasan a una unidad), **V69** (asignaciones por ticket de la cuenta y reparto histórico) y **V70** (retirada de los recursos antiguos `Button.Print` y `Button.OpenDrawer` para el sistema compartido de iconos).

V69 no reescribe tickets, stock ni la deuda global del cliente. Una aplicación antigua no puede mostrar correctamente las nuevas asignaciones por ticket: volver solo a un ejecutable anterior no deshace los cambios contables. Conserva la copia y un plan de restauración probado.
