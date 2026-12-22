# Retail POS 3.4.0

**Abre la lista de clientes directamente desde la pantalla de venta.**

Retail POS 3.4.0 permite a los roles de vendedor y empleado acceder a la lista de clientes existente desde la navegación principal. Los encargados y administradores mantienen su acceso actual. La ficha del cliente y los flujos de cuenta y liquidación de visitas no cambian.

## Busca clientes mientras atiendes una venta

Los cajeros con el rol de vendedor o empleado pueden abrir **Clientes** desde la navegación lateral y utilizar la lista de clientes y la ficha existentes. Esto permite consultar clientes sin salir del flujo habitual de venta para ir a administración. Los permisos del rol siguen determinando el acceso.

## Actualización desde la 3.3.0

Esta versión añade la migración **V65**. En las bases de datos existentes, concede el permiso de lista de clientes al rol de empleado instalado y conserva el resto de sus permisos personalizados. Las plantillas predeterminadas de los roles de vendedor y empleado también incluyen este permiso. La migración se aplica automáticamente al iniciar la aplicación; haz una copia de seguridad de la base de datos de la tienda antes de actualizar.
