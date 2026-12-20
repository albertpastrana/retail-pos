# Retail POS 3.3.0

**Devuelve artículos a la cuenta del cliente. Liquida una visita desde un solo lugar. Abre Retail POS como una app de Mac.**

Retail POS 3.3.0 conecta las ventas a cuenta, las devoluciones y los cobros, aclara el cierre de caja y añade una aplicación nativa de macOS junto a los paquetes portables. Las notas de versión están disponibles sin conexión en inglés, catalán y castellano.

## Devuelve artículos sin pagar la deuda en efectivo

Elige **Reducir cuenta** cuando un cliente con deuda devuelve artículos. La opción queda preseleccionada si la venta original incluía un pago a cuenta. Una devolución de 150 € a la cuenta sobre una deuda de 200 € deja 50 € pendientes, sin sacar efectivo de la caja.

La reducción de la cuenta no puede generar un saldo a favor del cliente. Si la devolución supera la deuda pendiente, redúcela hasta cero y devuelve el exceso por separado, con el vale preseleccionado y las opciones de efectivo o tarjeta según los permisos. El tique de devolución y las reimpresiones conservan el saldo de la cuenta en el momento de la devolución.

## Consulta la cuenta y liquida una visita

La pestaña **Cuenta** de la ficha del cliente muestra el saldo, el límite de deuda y los movimientos, con saldos acumulados y ventas a cuenta pagadas o pendientes. Cobra toda la deuda o solo una parte, consulta el saldo que quedará e imprime un recibo de cobro o un extracto de la cuenta. Los pagos reducen el saldo global de la cuenta; no se asignan a tiques concretos. Si el saldo guardado y la suma de los movimientos no coinciden, se informa de la discrepancia sin corregirla silenciosamente.

Desde **Liquidar visita**, revisa los artículos pendientes, elige las cantidades que se devuelven y cobra todo el saldo restante, una parte o nada. Por defecto, los artículos se conservan. Las devoluciones vinculadas a cada venta y el cobro opcional se guardan conjuntamente: si la operación falla, no queda una parte de la visita registrada. Las devoluciones reponen las existencias por el circuito habitual y la pantalla también gestiona las que superan la deuda.

Se mantienen los permisos y la autorización de supervisión. Antes de guardar se vuelven a comprobar el saldo y los artículos pendientes; si otra caja los ha cambiado, actualiza los datos y revisa la operación. Los cobros y las devoluciones con tarjeta se hacen en el terminal bancario independiente y se registran en el TPV; no se procesan mediante una conexión bancaria integrada.

## Cierra la caja con cifras más claras

La pantalla de cierre renovada separa la información de los pagos del efectivo del cajón y muestra más claramente cuándo todavía no hay ninguna sesión abierta. Las ventas y las devoluciones a cuenta no se cuentan como entradas o salidas de efectivo; los cobros y las devoluciones reales en efectivo, sí.

Las devoluciones, los cambios y las correcciones de tiques también tratan de forma más coherente los descuentos originales, los importes de fidelización, las devoluciones vinculadas y las sesiones de caja cerradas. Las bases de ventas por categoría se cuentan una sola vez cuando un tique tiene impuestos compuestos.

## Elige categorías y aplica el precio que has introducido

Los filtros de gestión de productos, el buscador de productos de ventas y el editor de categorías por lotes utilizan el selector jerárquico de categorías. La búsqueda se limita al nivel de categoría actual. Puedes borrar el filtro para mostrar todas las categorías, y seleccionar una categoría padre incluye sus descendientes. La asignación por lotes mantiene una opción independiente para no hacer cambios y permite elegir una categoría padre.

Los cambios manuales de precio por lotes tienen prioridad sobre las reglas de precio de marca. Los precios fijos, los cambios porcentuales y los ajustes absolutos también se aplican a los productos con precio reglado, incluso si a la vez se cambia su categoría. Se mantienen la vista previa, la gestión de conflictos y la opción de deshacer.

## Instala una aplicación nativa de Mac

Los Mac Intel y Apple Silicon disponen de DMG específicos para cada arquitectura con **Retail POS.app**. Abre la imagen de disco, copia la app a Aplicaciones e iníciala desde Finder o el Dock. Incluye Java 21: no hace falta instalar Java por separado ni usar un comando de terminal para ejecutarla. Se mantienen los paquetes portables para Windows, Linux y las dos arquitecturas de Mac, también con Java 21 incluido.

**La app de macOS no está firmada ni notarizada.** No es una distribución aprobada con Developer ID y Gatekeeper puede bloquear una copia descargada. La verificación del lanzador nativo no acredita la aceptación de Gatekeeper.

Para actualizar la app nativa, utiliza el aviso de versión o la página de descarga, sal de Retail POS y sustituye toda la app con el nuevo DMG. Este formato no ofrece el actualizador por sustitución de paquetes portables. La configuración y las bases de datos siguen siendo externas; los registros de la app nativa están en `~/Library/Logs/Retail POS/`.

## Actualización desde la 3.2.0

Haz una copia de seguridad de la base de datos de la tienda antes de instalar la actualización y coordínala entre todos los terminales que la comparten. Esta versión añade la migración **V64**, que guarda la venta original de las nuevas devoluciones vinculadas en Derby, MySQL y PostgreSQL. Las devoluciones históricas mantienen vacío el vínculo con la venta original; no se reconstruye automáticamente.

Conserva la aplicación anterior junto con la copia de seguridad previa para poder volver atrás. Restaurar esa copia elimina de la base de datos restaurada las ventas y otras operaciones registradas después de hacerla. Detén todos los terminales y otros procesos que escriban en la base de datos antes de preservar una copia del estado actual, y mantenlos detenidos hasta que termine la restauración. Utiliza la copia preservada para conciliar las operaciones posteriores a la actualización que deban conservarse.
