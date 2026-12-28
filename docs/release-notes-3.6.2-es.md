# Retail POS 3.6.2

**Devuelve los artículos a su precio original y conserva los emojis de los mensajes de WhatsApp.**

Retail POS 3.6.2 corrige los importes de devolución de los artículos y el traspaso de los mensajes prerellenados de WhatsApp.

## Conserva el precio original de los artículos en las devoluciones

Las devoluciones desde el historial de ventas, los cambios y las devoluciones de la cuenta de cliente utilizan los precios y descuentos de línea del ticket original. Los descuentos globales y los canjes de victorinas separados ya no se prorratean en el precio de los artículos devueltos, tampoco en devoluciones parciales o sucesivas.

Por ejemplo, un artículo vendido a 29,95 € se devuelve a 29,95 € aunque el ticket también incluya un canje separado de victorinas. Las líneas de descuento independientes no se revierten automáticamente. Se mantienen los límites de cantidad, los vínculos con las líneas originales y la validación del pago.

Solo cambia el cálculo de las devoluciones nuevas: las ventas y devoluciones ya guardadas no se reescriben.

## Conserva los emojis de WhatsApp

Los mensajes prerellenados de recogida abren directamente la dirección de WhatsApp, evitando una redirección del enlace corto que podía sustituir emojis válidos por caracteres de sustitución. Se conservan los acentos, los saltos de línea y el resto de texto Unicode.

Los enlaces de contacto genéricos no cambian. Abrir WhatsApp no envía automáticamente ni marca el pedido como avisado. La representación de los emojis en el campo de configuración del TPV no cambia.

## Actualización desde la 3.6.1

Haz una copia de seguridad de la base de datos de la tienda antes de actualizar. Este parche no añade migraciones de base de datos ni correcciones automáticas de los tickets históricos.
