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

Esta versión añade la migración **V64**, que guarda la venta original de las nuevas devoluciones vinculadas en Derby, MySQL y PostgreSQL. Las devoluciones históricas mantienen vacío el vínculo con la venta original; no se reconstruye automáticamente.

**Actualiza todos los terminales a la vez; no mezcles versiones antiguas y nuevas que escriban datos.** Detén todas las cajas y otros procesos que escriban en la base de datos, haz una copia de seguridad y comprueba que se puede utilizar, sustituye todas las copias antiguas de la aplicación y desactiva los lanzadores antiguos. Impide que los clientes antiguos vuelvan a conectarse, cambiando su acceso a la base de datos si no se pueden eliminar. Ejecuta la migración una sola vez y reinicia únicamente las cajas actualizadas después de comprobar que V64 ha terminado correctamente y que ningún proceso antiguo puede volver a escribir datos. No empieces devoluciones vinculadas hasta que este cambio se haya completado.

Conserva la aplicación anterior y la copia previa correspondiente. Solo antes de la primera operación real con V64, si el cambio falla, puedes restaurar esa copia con todos los procesos de escritura detenidos y reiniciar la versión anterior correspondiente. Nunca ejecutes una aplicación antigua contra la base de datos V64 en uso.

Después de cualquier operación real con V64, la recuperación debe preservar el nuevo estado. Detén todos los procesos de escritura y conserva una copia coherente de la base de datos V64 actual, los registros de recuperación disponibles y los informes de operaciones y lotes del terminal bancario externo. Recupera manteniendo V64: repara el despliegue o recupera la última copia coherente de V64 con los registros de reejecución disponibles. Concilia los tiques confirmados en el TPV, las sesiones de caja, los saldos de los clientes, las existencias, los vales emitidos y utilizados y los resultados del terminal externo antes de reanudar las ventas o repetir un cobro o una devolución. Un tique ausente o ambiguo en el TPV no autoriza a repetir una operación en el terminal bancario. Restaurar la copia previa después del uso real no es una bajada de versión compatible con la preservación del estado: pierde la actividad posterior y no deshace los movimientos de dinero externos ni los vales. Mantén los procesos de escritura detenidos hasta que la actividad conservada se haya recuperado y conciliado.
