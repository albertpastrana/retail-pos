# Retail POS 3.2.0

**Encuentra los productos más rápido. Consulta cifras más claras. Descubre las novedades sin salir del TPV.**

Retail POS 3.2.0 incorpora mejoras prácticas para atender a la clientela y revisar el negocio: una búsqueda de productos más flexible, precios más coherentes entre pantallas, ventas agrupadas por modelo y notas de versión disponibles dentro de la aplicación en inglés, catalán y castellano.

## Encuentra el producto con la información que tienes

Una misma búsqueda ya puede combinar palabras de distintos campos de la ficha del producto. Escribe parte del nombre junto con la marca, la referencia, el modelo, el código de barras o la categoría: cada palabra debe coincidir en algún campo, sin necesidad de saber en cuál se encuentra.

El buscador de ventas, la administración de productos y la vista general de existencias comparten este criterio de búsqueda. El filtro de categoría sigue disponible para acotar los resultados sin perder la flexibilidad del campo de texto.

## Ten el precio de venta a la vista

Los botones del catálogo ahora muestran un precio junto al nombre del producto, y el buscador compartido muestra el PVP con impuestos desde cualquier pantalla, también en reposición.

Cuando se abre desde una venta, el buscador conserva la fecha del ticket y el contexto fiscal del cliente. Los precios de los botones del catálogo siguen respetando la configuración existente de visualización de los impuestos.

## Revisa las ventas por modelo y con impuestos

La visión del negocio agrupa las tallas y los colores de un mismo modelo guardado en la lista de más vendidos y los ordena por las unidades totales vendidas. Así resulta más fácil identificar qué modelos tienen salida, sin tener que interpretar cada variante por separado.

Los importes de ventas por producto incluyen los impuestos, y los totales de la visión del negocio siguen los importes de los pagos registrados, incluidas las ventas cargadas a la cuenta del cliente. El reparto de los impuestos en los informes de productos también trata de forma más coherente los impuestos compuestos y los cambios con base imponible neta cero; no modifica los tickets guardados.

## Elige las fechas de la misma manera en los informes

Ventas por producto, ventas por forma de pago, resumen de impuestos, informes de cierre de caja y búsqueda de tickets ya comparten un único calendario de intervalos. Elige el primer y el último día en el mismo diálogo y comprueba el intervalo resaltado antes de aplicarlo.

La búsqueda de tickets incluye el último día completo y permite borrar las fechas para buscar sin esa restricción. Cancelar conserva la selección anterior, y cada informe mantiene su forma habitual de cargar los datos.

## Edita el catálogo con más confianza

Cambiar una marca conserva la identidad del modelo guardado del producto, de modo que las variantes se mantienen agrupadas en lugar de reinterpretarse a partir del nombre de la nueva marca. Las importaciones de catálogo y las herramientas de precios también respetan los modelos indicados explícitamente.

Volver a entrar en Productos después de guardar ya no muestra un aviso falso de cambios pendientes. Las modificaciones reales siguen ofreciendo Cancelar, Descartar y Guardar, con la confirmación traducida al inglés, catalán y castellano.

## Lee las novedades dentro de la aplicación

Después de actualizar, la primera persona que entra en el espacio de trabajo de cada terminal ve un resumen breve una sola vez, en el idioma de la aplicación. También funciona después de una instalación manual o con la comprobación de actualizaciones desactivada.

Menú > Novedades mantiene todo el historial de versiones incluido disponible sin conexión y para todos los roles. Las notas de la 3.2.0 se incluyen en inglés, catalán y castellano; las versiones anteriores muestran la traducción disponible o, si no la hay, el texto inglés. Las acciones accesibles con teclado y el desplazamiento del contenido permiten leer tanto el resumen como las notas completas en ventanas más pequeñas.

## Revisa las integraciones especiales de códigos de barras

Los formatos de código de barras con importe incorporado ahora están desactivados si no se habilitan expresamente en cada terminal. Los códigos completos de producto y sus alias tienen prioridad; si el código completo se encuentra en el catálogo de apoyo, se sigue el proceso habitual de alta antes de considerar cualquier formato opcional de importe.

Las instalaciones que utilizan los formatos antiguos de ticket externo o precio variable deben revisar la configuración local de arranque. Hay que definir `scanner.embedded.ticketPrefix` y/o `scanner.embedded.pricePrefix` con los prefijos distintos de tres dígitos que correspondan; las convenciones anteriores eran `250` y `210`, respectivamente. Estos formatos requieren un EAN-13 válido con el dígito de control correcto. Es una configuración local de cada terminal, no una nueva opción en la pantalla de configuración.

## Actualización desde la 3.1.0

Haz una copia de seguridad de la base de datos de la tienda antes de instalar la actualización. El paso de la 3.1.0 a la 3.2.0 no añade ninguna migración de base de datos; las instalaciones de versiones anteriores sí aplican las actualizaciones intermedias.

Si es necesario volver a la versión anterior, conserva conjuntamente la aplicación anterior y la copia de la base de datos realizada antes de actualizar. Restaurar esa copia elimina de la base restaurada las ventas y otras operaciones registradas después de hacerla. Detén todos los terminales y cualquier otro proceso que escriba en la base de datos antes de copiar la base actual, y mantenlos detenidos hasta que se haya completado la restauración. Utiliza la copia conservada de la base actual para conciliar las operaciones posteriores a la actualización que deban conservarse.

Hay paquetes portables para Windows, Linux, Mac Intel y Mac con Apple Silicon, con Java 21 incluido.
