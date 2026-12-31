# Retail POS 3.7.0

**Contabiliza los productos recibidos y deja los códigos desconocidos pendientes en el mismo albarán.**

Retail POS 3.7.0 añade recepciones parciales de mercancía, facilita cambiar de proveedor y permite buscar clientes sin distinguir acentos.

## Contabiliza una recepción por partes

Cuando una entrega contiene productos conocidos y códigos desconocidos, confirma las líneas conocidas sin esperar a dar de alta todos los productos. Solo esas líneas actualizan el stock y el diario de stock, y se retiran de la recepción abierta después de contabilizarlas.

Los códigos desconocidos y sus cantidades quedan pendientes en la misma recepción abierta. Da de alta los productos en el catálogo, resuelve las líneas pendientes y contabiliza el resto más adelante, sin volver a contabilizar las líneas anteriores. No se puede contabilizar una recepción que solo contenga productos desconocidos.

La pantalla de revisión explica qué queda pendiente y permanece abierta tras una contabilización parcial. La gestión de pedidos de clientes y de avisos explícitos sigue aplicándose a los productos que se han recibido realmente.

## Cambia el proveedor de una solicitud pedida

En Administración → Reposición, utiliza Cambiar proveedor en una solicitud ya pedida cuando el proveedor inicial no la pueda servir. Si no tiene proveedor, la acción indica Asignar proveedor. El cambio conserva el estado, el cliente, la nota y la identidad de la solicitud.

El historial de solicitudes recibidas y entregadas sigue protegido. La asignación masiva de proveedor sigue limitada a las solicitudes pendientes.

## Encuentra más fácilmente la recepción de mercancía y los clientes

- La pantalla inicial de administración presenta el flujo habitual del catálogo como Gestión de productos y stock, con indicaciones sobre productos, precios y mercancía recibida.
- La recepción de mercancía aparece como un flujo propio que se puede buscar dentro de Stock, respetando los permisos de acceso existentes.
- Reposición y pedidos tiene un icono de lista con pinza en la barra lateral, distinto de la caja del catálogo, tanto en el menú desplegado como en el compacto.
- La búsqueda de nombres en Clientes y en el buscador compartido ignora acentos y mayúsculas. Las consultas con o sin acento encuentran los mismos nombres, sin modificar los nombres guardados, la búsqueda por teléfono, los filtros de activos/deuda ni el orden de los resultados.

## Actualización desde la 3.6.2

Haz una copia de seguridad de la base de datos de la tienda antes de actualizar. Esta versión no añade migraciones de base de datos.

Tras contabilizar parcialmente una recepción, continúa con las líneas que quedan pendientes en lugar de volver a escanear los productos ya contabilizados. El stock ya se ha actualizado con esas líneas.
