# Grid Service — solución técnica

Servicio de gestión y resolución de parrillas de productos. La administración guarda la definición de una parrilla; el cliente consulta los productos que la ocupan en un instante determinado, aplicando las prioridades, la ventana de publicación y el stock actual.

El enunciado original se conserva en [Readme.md](Readme.md). Los contratos de referencia son [Grid API](wiki/grid-openapi3_1.yaml) y [Stock API](wiki/stock-service-openapi3_1.yaml). El catálogo de ejemplo está en [data/productos.csv](data/productos.csv).

**Guía de lectura:** los apartados 1–3 permiten ejecutar y comprobar la solución; los apartados 4–10 explican las decisiones de diseño e implementación; los apartados 11–14 recogen las pruebas, las limitaciones y el estado de entrega.

## 1. Arranque rápido con Docker

Requisitos: Docker Engine con Docker Compose v2, o Docker Desktop, y acceso a los registros de imágenes y repositorios Maven para la primera construcción. No es necesario instalar Java, Maven, Node.js ni una base de datos en el equipo evaluador.

Desde la raíz del repositorio:

```bash
docker compose up --build -d
docker compose ps
docker compose logs backend
```

También se admite `docker compose up` en primer plano. El arranque del backend se inicia cuando WireMock supera su comprobación de salud. La aplicación crea el esquema e importa los 30 productos originales. Comprobar en los logs el mensaje `Imported 30 products into the catalog` antes de realizar las pruebas.

| Recurso | URL |
| --- | --- |
| Inicio del cliente | <http://localhost:8080/> |
| Administración | <http://localhost:8080/admin> |
| Vista de una parrilla | <http://localhost:8080/grid/demo-grid> |
| API de parrillas | <http://localhost:8080/grids/demo-grid> |
| Servicio de stock | <http://localhost:8088/stock/query> (POST) |
| Salud de WireMock | <http://localhost:8088/__admin/health> |

La parrilla `demo-grid` debe crearse antes de consultarla; no se precargan definiciones de parrillas. Los puertos se publican únicamente en la interfaz de loopback del host. No hay un proceso frontend separado.

Para detener la aplicación sin borrar datos:

```bash
docker compose down
```

El volumen `grid-data` conserva las definiciones entre arranques. `docker compose down -v` elimina también ese volumen y sus datos; utilizarlo únicamente si se desea reiniciar el entorno de demostración desde cero. Si se reutiliza un volumen creado por otra versión de H2, conviene realizar una copia de seguridad y verificar su compatibilidad antes de actualizar la imagen.

## 2. Demostración funcional

### Administración y cliente

1. Abrir `/admin` y escribir el identificador `demo-grid`, el nombre `Demo Grid` y 3 columnas.
2. Dejar vacíos ambos límites de publicación. Añadir cuatro posiciones, con estos candidatos en el orden indicado:

| Posición | Candidatos |
| ---: | --- |
| 1 | `P001,P002` |
| 2 | `P003,P004` |
| 3 | `P001` |
| 4 | `P005` |

3. Pulsar **Guardar definición**. La primera creación devuelve HTTP 201; volver a guardar con el mismo identificador devuelve HTTP 200 y reemplaza la definición completa.
4. Abrir `/grid/demo-grid`, directamente desde el enlace de administración o mediante la página de inicio.

Resultado esperado con el mock original: tres productos, en tres columnas, y una posición sin resolver.

| Índice de posición | Índice de candidato | Producto | Precio |
| ---: | ---: | --- | ---: |
| 0 | 0 | P001 — Camisa popelín oversize | 35,95 EUR |
| 1 | 1 | P004 — Pantalón wide leg tiro alto | 39,95 EUR |
| 3 | 0 | P005 — Jeans straight fit | 35,95 EUR |

P003 está agotado y P001 no puede repetirse en la tercera posición. Las URLs del CSV son marcadores de posición; si no se carga la imagen, la interfaz conserva el nombre y el precio y muestra un texto alternativo.

### Otros escenarios de comprobación

| Definición o consulta | Resultado esperado |
| --- | --- |
| Una posición con `P003` | 200, lista de ítems vacía y una posición sin resolver |
| Una posición con `P029,P001` | 200, P029 con `UNKNOWN`, por el 503 del mock |
| Una posición con `P030,P001` | 200, P030 con `UNKNOWN`, por el retraso de 3 segundos del mock y el timeout configurado de 1 segundo |
| Una posición con `P999` | 422 al guardar: producto desconocido |
| Una parrilla inexistente | 404: `Grid not found` |
| Una parrilla existente fuera de su ventana | 404: `Grid not published at the requested time` |
| Ventana con `from` igual o posterior a `to` | 422 al guardar |

Para comprobar la persistencia, guardar `demo-grid`, detener los contenedores con `docker compose down`, ejecutar de nuevo `docker compose up -d` y consultar la misma parrilla. La definición debe seguir disponible; la resolución vuelve a consultar el stock.

## 3. Contrato REST

La API de negocio expone exclusivamente las dos operaciones definidas en el OpenAPI original. Las rutas del frontend sirven páginas, no introducen operaciones adicionales de negocio.

| Método y ruta | Respuesta de éxito | Responsabilidad |
| --- | --- | --- |
| `PUT /grids/{gridId}` | 201 o 200 | Crear o sustituir toda la definición; validar el catálogo, sin consultar stock |
| `GET /grids/{gridId}?at=...` | 200 | Resolver la definición utilizando el stock actual |

### Guardar una definición

Ejemplo de cuerpo JSON (`Content-Type: application/json`):

```json
{
  "name": "Demo Grid",
  "columns": 3,
  "slots": [
    { "candidateProductIds": ["P001", "P002"] },
    { "candidateProductIds": ["P003", "P004"] },
    { "candidateProductIds": ["P001"] },
    { "candidateProductIds": ["P005"] }
  ]
}
```

Ejemplo reproducible en PowerShell (Windows):

```powershell
$base = 'http://localhost:8080'
$definition = @{
    name = 'Demo Grid'
    columns = 3
    slots = @(
        @{ candidateProductIds = @('P001', 'P002') }
        @{ candidateProductIds = @('P003', 'P004') }
        @{ candidateProductIds = @('P001') }
        @{ candidateProductIds = @('P005') }
    )
} | ConvertTo-Json -Depth 6
Invoke-RestMethod -Method Put -Uri "$base/grids/demo-grid" `
    -ContentType 'application/json' -Body $definition
Invoke-RestMethod -Uri "$base/grids/demo-grid" | ConvertTo-Json -Depth 8
```

En Linux o macOS se puede guardar la misma definición con `curl`, sin depender de un cliente REST gráfico:

```bash
curl -i -X PUT http://localhost:8080/grids/demo-grid \
  -H 'Content-Type: application/json' --data-binary @- <<'JSON'
{
  "name": "Demo Grid",
  "columns": 3,
  "slots": [
    {"candidateProductIds": ["P001", "P002"]},
    {"candidateProductIds": ["P003", "P004"]},
    {"candidateProductIds": ["P001"]},
    {"candidateProductIds": ["P005"]}
  ]
}
JSON
curl -i http://localhost:8080/grids/demo-grid
```

El PUT devuelve `id`, `name`, `columns`, `slots`, la ventana `publication` cuando se ha especificado y `updatedAt`. Repetir un PUT deja la misma definición lógica, aunque el instante de actualización puede cambiar. Un PUT inválido no altera una definición existente. El stock no interviene en la escritura.

### Consultar una parrilla

Ejemplo reducido de una definición de una sola posición que selecciona P001 (el instante es ilustrativo):

```json
{
  "id": "example-grid",
  "name": "Example Grid",
  "columns": 3,
  "resolvedAt": "2026-12-29T12:00:00Z",
  "unresolvedSlots": 0,
  "items": [
    {
      "slotIndex": 0,
      "candidateIndex": 0,
      "availability": "IN_STOCK",
      "product": {
        "id": "P001",
        "name": "Camisa popelín oversize",
        "description": "Camisa de popelín de algodón con corte oversize y cuello clásico.",
        "media": [
          "https://example.com/placeholder/catalogo/P001/1.jpg",
          "https://example.com/placeholder/catalogo/P001/2.jpg"
        ],
        "price": 35.95,
        "currency": "EUR"
      }
    }
  ]
}
```

La ventana de publicación admite límites independientes: `from` inclusivo y `to` exclusivo. Si existen los dos, se comparan como instantes y se exige `from < to`. Sin ventana ni límites, la parrilla está siempre publicada.

El parámetro `at` acepta una fecha ISO 8601 con offset o `Z`. Sirve únicamente para decidir si la definición está publicada, no para consultar stock histórico. En una URL debe codificarse el signo `+` de un offset positivo como `%2B`:

```text
/grids/demo-grid?at=2027-01-07T10:00:00%2B01:00
/grid/demo-grid?at=2027-01-07T10:00:00%2B01:00
```

Sin `at`, el caso de uso toma la hora actual. `resolvedAt` procede del reloj de la aplicación después de consultar catálogo y stock. Los índices son de base cero y se preservan aunque haya posiciones sin resolver. El resultado nunca incluye ítems con `OUT_OF_STOCK`.

### Validación y errores

`GridRequestMapper` valida el JSON antes de construir el comando. Se evita la coerción de strings y booleanos a números o de números a identificadores. Se comprueba el identificador (`^[a-z0-9-]{3,40}$`), longitud de nombre (1–80 caracteres), columnas (1–4), posiciones (1–60), candidatos (1–5 por posición y únicos dentro de ella) y formato de fechas. También se rechazan claves JSON duplicadas y contenido adicional después del objeto. Los enteros matemáticos como `3.0` son aceptables según la semántica de JSON Schema; no se admiten valores fraccionarios como `3.5`.

| Estado | Motivo | Ejemplo de `info` |
| --- | --- | --- |
| 400 | Formato, tipo, campo obligatorio o rango inválido | `Invalid gridId` |
| 404 | Definición inexistente | `Grid not found` |
| 404 | Fuera de la ventana de publicación | `Grid not published at the requested time` |
| 422 | Referencias desconocidas | `Unknown product ids: P999` |
| 422 | Ventana incoherente | `publication.from must be before publication.to` |
| 502 | Respuesta inesperada del servicio externo | `Invalid stock service response` |

El cuerpo de estos errores tiene la forma `{"info":"..."}`. El 502 es una decisión adicional para errores de protocolo del upstream, no una operación nueva de la API. Las respuestas GET y los errores gestionados incorporan `Cache-Control: no-store` para evitar reutilizar resultados de stock o estados de publicación obsoletos.

## 4. Tecnologías y justificación

| Tecnología | Uso y motivo |
| --- | --- |
| Java 25 LTS | Records, colecciones inmutables y API de fechas; versión permitida en la prueba |
| Spring Boot 3.5.16 y Spring MVC | Aplicación web síncrona, inyección de dependencias y servidor embebido; conserva la integración con JUnit 5 solicitada |
| Maven Wrapper | Construcción reproducible con la versión Maven definida por el repositorio, sin instalación global |
| Jackson | Lectura JSON estricta y DTO de respuesta independientes del dominio |
| Spring Data JPA / Hibernate | Persistencia transaccional del agregado de definición de parrilla |
| Spring JDBC | Consultas por IDs e inserción masiva del catálogo, sin cargar entidades innecesarias |
| H2 | Almacenamiento ligero, sin un servicio de base de datos externo; persistente en Docker |
| Apache Commons CSV | Lectura progresiva de CSV, incluidos campos entrecomillados y cabeceras |
| RestClient / JDK HttpClient | Petición HTTP síncrona y cliente reutilizable, sin introducir una pila reactiva |
| JUnit 5, Mockito, AssertJ y MockMvc | Pruebas de dominio, casos de uso y contrato HTTP |
| WireMock 3.9.2 | Simulación del servicio externo; se conservan los mappings suministrados |
| JaCoCo | Informe de cobertura y umbral automático de líneas del 81 % |
| HTML, CSS y JavaScript | Frontal funcional sin dependencias, servido por el mismo backend |
| Docker Compose | Ejecución completa y aislada con dos contenedores y un volumen |

Se evita introducir componentes no requeridos (mensajería, caché distribuida, autenticación, servicios independientes o un framework SPA). Las dependencias se concentran en `pom.xml`; las versiones de mantenimiento que se apartan del BOM se declaran de forma explícita.

### Elección de los mecanismos de persistencia

JPA y JDBC tienen responsabilidades distintas y comparten la misma base H2. JPA representa el agregado de definición, conserva la colección ordenada y permite utilizar el control transaccional y de concurrencia de Hibernate. JDBC proporciona consultas por clave y cargas por lotes de productos sin crear entidades gestionadas ni ampliar el contexto de persistencia con todo el catálogo. Ambos están detrás de puertos: el caso de uso no decide qué tecnología de persistencia ejecutar.

H2 cumple el criterio de inicialización de datos del ejercicio y evita instalar un servidor externo. La elección de H2 en fichero dentro de Docker facilita probar la persistencia sin añadir otro contenedor; el almacenamiento en memoria durante las pruebas favorece el aislamiento. La estrategia para sustituir H2 en un escenario de producción se explica en el apartado 8.

## 5. Arquitectura hexagonal

El código se organiza bajo `com.erikj.grid`:

```text
com.erikj.grid
├── domain
│   ├── model           # Grid, Slot, Product, PublicationWindow, resultados
│   ├── service         # GridResolver
│   └── exception
├── application
│   ├── port/in         # SaveGridUseCase, ResolveGridUseCase
│   ├── port/out        # GridStorePort, ProductCatalogPort, StockPort
│   ├── model           # SaveGridCommand, SaveGridResult
│   ├── service         # SaveGridService, ResolveGridService
│   └── exception
└── infrastructure
    ├── adapter/in/rest # Controlador, mapper JSON, DTO, errores
    ├── adapter/in/web  # Rutas del frontend
    ├── adapter/out/persistence/catalog
    ├── adapter/out/persistence/grid
    ├── adapter/out/stock
    └── config          # Composición de dependencias y cliente HTTP
```

### Dependencias de código

```text
Infraestructura de entrada ──> Puertos de entrada (application)
                                      ^
                                      | implementan
                               Servicios de aplicación
                                  |             |
                                  v             v
                               Dominio     Puertos de salida
                                                 ^
                                                 | implementan
                                      Adaptadores de salida
```

El dominio y la aplicación no importan Spring, JPA ni Jackson. Las implementaciones de infraestructura dependen de los contratos de aplicación, no al revés. `ApplicationConfig` construye los casos de uso mediante inyección por constructor; `StockClientConfig` configura el adaptador HTTP. Los DTO, modelos del dominio y entidades de persistencia son representaciones distintas.

### Dependencias en compilación frente a invocación en ejecución

Las flechas siguientes significan dependencia de código (importación o uso de un tipo), no el orden temporal de las llamadas:

```text
GridController
  ├─> SaveGridUseCase, ResolveGridUseCase
  ├─> GridRequestMapper
  └─> DTO de respuesta

SaveGridService
  ├─> SaveGridUseCase (implementación)
  ├─> ProductCatalogPort, GridStorePort
  └─> Grid, Clock

ResolveGridService
  ├─> ResolveGridUseCase (implementación)
  ├─> GridStorePort, ProductCatalogPort, StockPort
  └─> GridResolver, modelos de dominio, Clock

GridPersistenceAdapter ──> GridStorePort, repositorio JPA, mapper
ProductCatalogPersistenceAdapter ──> ProductCatalogPort, JDBC
StockRestClientAdapter ──> StockPort, RestClient, Jackson
ApplicationConfig ──> puertos, casos de uso, GridResolver, Clock
StockClientConfig ──> StockPort, StockRestClientAdapter, cliente HTTP
```

En ejecución, `ResolveGridService` invoca el puerto `StockPort` y se ejecuta `StockRestClientAdapter` porque Spring conecta ambas partes. En compilación, el servicio no depende de la clase del adaptador. De este modo, sustituir el proveedor de stock o el motor de almacenamiento requiere otra implementación del puerto y su configuración, no cambiar el algoritmo de resolución.

### Responsabilidades por capa

| Componente | Responsabilidad |
| --- | --- |
| `Grid`, `Slot`, `PublicationWindow` | Definición, alternativas ordenadas e invariantes temporales |
| `Product`, `StockAvailability` | Información de catálogo y elegibilidad por stock |
| `GridResolver`, `ResolvedGrid`, `ResolvedItem` | Selección determinista y resultado derivado |
| `SaveGridCommand`, `SaveGridResult` | Entrada de aplicación y resultado con distinción entre creación y reemplazo |
| `SaveGridUseCase`, `ResolveGridUseCase` | Contratos de entrada de la aplicación |
| `SaveGridService`, `ResolveGridService` | Orquestación de validación, persistencia, publicación y resolución, sin detalles de HTTP o SQL |
| `GridStorePort`, `ProductCatalogPort`, `StockPort` | Capacidades externas requeridas por los casos de uso |
| `GridController`, `GridRequestMapper` | Recepción HTTP, interpretación del contrato JSON y delegación al puerto de entrada |
| `SavedGridResponse`, `ResolvedGridResponse`, `GridExceptionHandler` | Representaciones HTTP y traducción de excepciones al estado y cuerpo del contrato |
| `GridPersistenceAdapter`, `SpringDataGridRepository` | Frontera transaccional y acceso a las definiciones |
| `GridJpaEntity`, `GridCandidateJpaValue`, `GridPersistenceMapper` | Modelo relacional y traducción entre dominio y persistencia |
| `ProductCatalogPersistenceAdapter` | Recuperación de IDs y productos mediante SQL parametrizado |
| `ProductCatalogImporter`, `ProductCsvReader` | Inicialización del catálogo, análisis del CSV y carga por lotes |
| `StockRestClientAdapter` | Traducción al protocolo del stock y tratamiento de fallos de integración |
| `FrontendController` | Reenvío a las páginas estáticas; no ejecuta reglas de negocio |
| `ApplicationConfig`, `StockClientConfig` | Composición de la aplicación y configuración del transporte |

La inicialización del catálogo es un mecanismo de infraestructura ejecutado al arrancar. No es un caso de uso público ni una tercera operación REST. La aplicación consume el catálogo mediante `ProductCatalogPort`, independientemente de cómo se haya inicializado.

### Separación de modelos

```text
JSON de entrada -> GridRequestMapper -> SaveGridCommand -> Grid
                                                          ^  |
                                                          |  v
                                                     GridPersistenceMapper
                                                          ^  |
                                                          |  v
                                                GridJpaEntity / candidatos

Grid -> SavedGridResponse -> JSON de guardado
Grid + Product + StockAvailability -> GridResolver -> ResolvedGrid
ResolvedGrid -> ResolvedGridResponse -> JSON de consulta
```

El contrato HTTP distingue una definición guardada de una parrilla resuelta. No se serializan entidades JPA directamente; tampoco se persisten DTO de respuesta o resultados de stock. El modelo de dominio conserva los conceptos de negocio mientras la persistencia aplanada de candidatos y los índices de respuesta siguen sus propios requisitos técnicos. La colección JPA es gestionada por Hibernate y las listas del dominio son copias inmutables: no se comparte una colección mutable entre ambos modelos.

Esta separación se realiza mediante paquetes e interfaces en un único módulo Maven, sin imponer módulos físicos o una dependencia adicional para comprobar arquitectura. Los tests del núcleo pueden construirse sin contexto Spring; el control de dependencias entre paquetes es una regla de diseño que debe mantenerse en las revisiones de código.

### Flujo del PUT

```text
GridController -> GridRequestMapper -> SaveGridUseCase
    -> SaveGridService -> ProductCatalogPort (IDs existentes)
                       -> GridStorePort (creación/reemplazo transaccional)
    <- SavedGridResponse + estado HTTP
```

El caso de uso reúne los IDs distintos en orden de primera aparición, obtiene los existentes en una consulta y comunica los desconocidos en ese mismo orden. Solo entonces persiste. No necesita el puerto de stock.

### Flujo del GET

```text
GridController -> ResolveGridUseCase -> ResolveGridService
    -> GridStorePort (definición)
    -> comprobar existencia y publicación
    -> ProductCatalogPort (productos en bloque)
    -> StockPort (una petición con todos los candidatos distintos)
    -> GridResolver (algoritmo puro)
    <- ResolvedGridResponse
```

El `GridResolver` encapsula la regla de selección. La infraestructura adapta datos y protocolos; no decide prioridades. Las transacciones de lectura de la definición no permanecen abiertas durante la llamada HTTP.

El flujo de datos de una consulta correcta utiliza `GridStorePort.findById`, `ProductCatalogPort.findByIds` y `StockPort.queryStock`. Si la definición no existe o no está publicada, el caso de uso termina antes de utilizar catálogo y stock. El `Clock` se consulta para la publicación cuando falta `at` y, de nuevo, para el instante de resolución tras obtener los datos externos.

### Modelado y principios

- `Grid` representa el agregado lógico de definición; `Slot` y `PublicationWindow` protegen las invariantes propias de sus valores. Los records y las copias defensivas evitan mutaciones de listas compartidas.
- `Product` representa la información de catálogo y utiliza `BigDecimal` para el precio. La resolución es un resultado derivado, no una entidad persistida.
- `Clock` permite evaluar publicación y timestamps de manera determinista en las pruebas.
- **Responsabilidad única (SRP):** `GridResolver` decide qué candidato seleccionar, `ResolveGridService` orquesta el caso de uso y `StockRestClientAdapter` interpreta el protocolo externo.
- **Abierto/cerrado (OCP):** es posible incorporar otra implementación de los puertos de persistencia o stock sin alterar las reglas de selección, siempre que respete sus contratos.
- **Sustitución (LSP):** un adaptador alternativo debe conservar el significado de sus operaciones; por ejemplo, devolver disponibilidad por identificador y no por posición de respuesta. Los mocks de los puertos permiten probar los casos de uso sin las implementaciones reales.
- **Segregación de interfaces (ISP):** `SaveGridUseCase` y `ResolveGridUseCase` son operaciones distintas; el guardado no depende del puerto de stock. El puerto del catálogo ofrece operaciones específicas para comprobar existencia y recuperar los productos.
- **Inversión de dependencias (DIP):** los servicios dependen de interfaces definidas en la aplicación, implementadas por infraestructura. La composición con Spring se realiza fuera del núcleo.

El modelado DDD es pragmático: el lenguaje del enunciado se refleja en los conceptos del dominio y las invariantes se protegen al construir los valores. No se añaden repositorios genéricos, eventos de dominio ni agregados adicionales sin una necesidad funcional.
- Las comprobaciones de formato del adaptador REST y las invariantes del dominio tienen finalidades distintas: devolver errores del contrato y mantener el modelo válido incluso fuera de HTTP.

## 6. Algoritmo y resiliencia

Los candidatos se recorren respetando el orden de posiciones y la prioridad dentro de cada una. La selección es definitiva durante esa consulta; no se busca maximizar el número de posiciones ocupadas.

```text
seleccionados = conjunto vacío
items = lista vacía
para cada posición, en orden:
    para cada candidato, en orden:
        si existe en catálogo, no está seleccionado y su stock es elegible:
            añadir ítem con los índices originales
            marcar candidato como seleccionado
            terminar esta posición
unresolvedSlots = total de posiciones - número de ítems
```

Con A = `[P001,P002]` y B = `[P001]`, ambos disponibles, se selecciona P001 para A y B queda sin resolver. No se reordena ni se reasigna A para ocupar B.

Para un total de C apariciones de candidatos (C ≤ 300), la deduplicación y la resolución tienen coste esperado O(C) mediante `LinkedHashSet`, `HashSet` y mapas. La memoria auxiliar es O(C), más los datos de producto recuperados. No depende linealmente del tamaño total del catálogo.

### Integración de stock

Se envía un único POST a `/stock/query` con `productIds` distintos, en orden de primera aparición, incluidos aquellos que ya no existan en el catálogo. La respuesta se indexa por ID, no por su posición. La elegibilidad final sigue exigiendo existencia en catálogo y unicidad.

| Respuesta del stock | Política |
| --- | --- |
| 200 y `available: true` | Elegible con `IN_STOCK` |
| 200 y `available: false` | No elegible |
| 5xx, fallo de transporte o timeout | Todos los IDs elegibles con `UNKNOWN` |
| ID solicitado ausente de un 200 | Respuesta de protocolo incompleta: HTTP 502 |
| ID adicional en un 200 | Se ignora |
| Estado distinto de 200 y 5xx, JSON inválido, ítem inválido o ID solicitado duplicado | Error de integración, HTTP 502 hacia el cliente |

El contrato del stock requiere una entrada por ID solicitado. Una respuesta 200 incompleta no equivale a una confirmación de falta de stock: se comprueba la presencia de todos los IDs antes de devolver el mapa al dominio. Se configura un segundo como timeout de conexión y lectura del cliente HTTP. No se realizan reintentos de aplicación ni se cachea el stock. El adaptador devuelve un mapa indexado por ID; `UNKNOWN` se propaga al núcleo como estado de elegibilidad, no como una excepción de transporte. La distinción entre degradación y error de protocolo evita ocultar respuestas inválidas del proveedor. El presupuesto de latencia de toda la petición también incluye persistencia, serialización y trabajo local; no se promete que cada GET completo tarde menos de un segundo. En una evolución de producción se medirían las latencias de cola y transporte y se establecería un presupuesto total extremo a extremo.

## 7. Persistencia e importación

```text
products
  PK product_id
  product_name, description, media_urls, price, currency

grid_definitions
  PK grid_id
  revision, grid_name, column_count, publication_present,
  publication_from, publication_to, updated_at
       1 |
         | N
grid_candidates
  PK (grid_id, candidate_order)
  FK grid_id -> grid_definitions.grid_id
  slot_index, product_id
```

`schema.sql` contiene el esquema y restricciones. La lista ordenada de candidatos se almacena como `@ElementCollection` y `@OrderColumn`, con su índice de posición para reconstruir los slots. El mapper traduce entre dominio y persistencia. La definición se recupera mediante `JOIN FETCH` para evitar consultas individuales de la colección. Se persiste explícitamente la presencia de una ventana vacía y los timestamps con precisión nanosegundo.

El guardado se realiza en una transacción. Se bloquea la fila existente para escritura, se conserva un campo de versión y se reemplaza la colección completa. Ante una colisión de clave primaria durante una creación concurrente, se reintenta una vez después del rollback. La prueba de concurrencia verifica que dos escrituras del mismo ID no informen ambas de una creación. Se permite que una definición haga referencia a un producto eliminado del catálogo en una importación posterior; el GET lo descarta según la regla de existencia.

### Catálogo

Al arrancar, `ProductCatalogImporter` lee el CSV original empaquetado como recurso. Valida sus cabeceras y los datos requeridos, interpreta los medios separados por `|`, mantiene su orden, aplica EUR si falta la moneda y conserva el precio con precisión decimal (`DECIMAL(19,4)`). Los campos descriptivos no requeridos por el contrato de salida no se almacenan.

El catálogo se refresca en una transacción, con lotes de 500 productos. Un error de lectura o inserción provoca rollback, en lugar de dejar una importación parcial. Las definiciones se conservan. Se utiliza JDBC parametrizado por IDs: el PUT solo recupera las claves existentes y el GET recupera únicamente los campos de los productos necesarios. El índice de clave primaria soporta ambos accesos. No se realizan consultas por candidato ni se carga todo el catálogo en memoria.

Las dos consultas del catálogo están separadas deliberadamente:

```sql
SELECT product_id
FROM products
WHERE product_id IN (:ids);

SELECT product_id, product_name, description, media_urls, price, currency
FROM products
WHERE product_id IN (:ids);
```

`:ids` se expande a parámetros por `NamedParameterJdbcTemplate`; no se concatena texto procedente del usuario. La primera consulta evita recuperar precios y descripciones cuando solamente se verifica la existencia. La segunda proporciona el mapa de productos necesario para resolver, sin recorrer el catálogo completo.

## 8. Escala: catálogo de 300.000 productos

La solución acota el trabajo de cada GET: recuperación de una definición con hasta 300 candidatos, una consulta SQL de productos y una llamada de stock. Con 300.000 productos, el tamaño del catálogo afecta principalmente al almacenamiento, los índices y la importación, no al número de llamadas por consulta. La complejidad real del SQL depende del plan elegido por la base de datos.

La importación por lotes mantiene acotada la colección de productos pendiente de insertar. El refresco transaccional completo puede consumir espacio de undo y tiempo de bloqueo proporcional al tamaño del catálogo; no es una estrategia de publicación en caliente para un servicio de alta disponibilidad. En producción evaluaría una tabla de staging, validación previa, cambios incrementales o publicación atómica por versión de catálogo.

H2 es adecuado para una demostración autocontenida. Para múltiples réplicas y escrituras concurrentes en producción, utilizaría una base relacional externa (por ejemplo PostgreSQL), migraciones versionadas, pool dimensionado y pruebas de concurrencia sobre el motor elegido. Evitaría replicar un fichero H2 local entre instancias. Una caché acotada de metadatos de catálogo podría estudiarse según el perfil de accesos y la invalidación, pero no de stock, que debe ser actual.

### Plan de medición

| Indicador | Método propuesto |
| --- | --- |
| Latencia GET y PUT p50/p95/p99 | Prueba de carga con parrillas de 1, 60 y 300 candidatos, catálogo de 300.000 productos y proporción de lecturas representativa |
| Throughput y errores | Aumentar concurrencia progresivamente; medir saturación del pool y servidor |
| Consultas SQL | Contar consultas por operación y estudiar `EXPLAIN` de las búsquedas por ID |
| Latencia y degradación del stock | Medir tiempos de conexión/lectura, timeouts, 5xx y proporción de resultados `UNKNOWN` |
| Importación | Filas/segundo, tiempo total, memoria máxima, espacio de disco y coste transaccional |
| Recursos JVM y BD | Heap, GC, CPU, conexiones y contención de escrituras |
| Consistencia | PUT simultáneos, lecturas durante reemplazos e integridad tras reinicios |

No se presentan cifras de rendimiento de 300.000 productos como mediciones realizadas: las pruebas existentes verifican el máximo de candidatos y varios lotes de importación, no sustituyen una prueba de carga representativa. Los objetivos de capacidad y latencia se fijarían con los requisitos de tráfico y SLO reales.

## 9. Frontend

Las páginas están en `src/main/resources/static`. `FrontendController` sirve las tres rutas solicitadas. Los módulos JavaScript separan el cliente HTTP común (`api.js`), búsqueda (`home.js`), administración (`admin.js`) y resolución visual (`grid.js`).

La administración permite añadir, eliminar y reordenar posiciones, escribir candidatos separados por comas, configurar columnas y enviar la definición completa por PUT. No existe una operación REST adicional para recuperar una definición editable. El cliente utiliza GET y reenvía `at` mediante los mecanismos estándar de codificación de URL. CSS Grid aplica el número de columnas recibido y conserva el orden de ítems. Se muestran carga, errores, ausencia de productos y stock no confirmado. Los textos se renderizan con `textContent` y las imágenes se limitan a URLs HTTP(S); no se utiliza HTML recibido del backend para construir el DOM.

## 10. Configuración y ejecución para desarrollo

Para ejecutar las pruebas o desarrollar fuera de Docker se necesita JDK 25. Maven se obtiene mediante el wrapper; la suite no requiere Docker ni una instancia de WireMock externa.

Windows (PowerShell):

```powershell
.\mvnw.cmd -v
.\mvnw.cmd clean verify
```

Linux/macOS:

```bash
./mvnw -v
./mvnw clean verify
```

Si el sistema no conserva el permiso de ejecución del wrapper, se puede invocar `sh ./mvnw clean verify`. En la ventana Maven de IntelliJ se introducen solamente los objetivos `clean verify`.

Para arrancar el backend localmente, detener antes el backend de Compose para evitar conflictos en el puerto 8080, iniciar el mock y ejecutar Spring Boot:

```bash
docker compose stop backend
docker compose up -d stock-service
./mvnw spring-boot:run
```

En Windows se usa `.\mvnw.cmd spring-boot:run`. En ejecución local, H2 es una base embebida en memoria por defecto y los datos no sobreviven al cierre de la JVM. Docker activa H2 en fichero y la inicialización del esquema en cada arranque.

| Configuración | Motivo |
| --- | --- |
| `spring.jpa.hibernate.ddl-auto: none` | El esquema se controla mediante SQL, sin modificaciones implícitas de Hibernate |
| `spring.jpa.open-in-view: false` | Evitar consultas fuera de la frontera transaccional durante la representación HTTP |
| Jackson: decimales exactos, rechazo de duplicados y tokens sobrantes | Evitar pérdida de precisión y JSON ambiguo en las validaciones |
| `stock.base-url` / `STOCK_BASE_URL` | Dirección configurable; localhost:8088 localmente y stock-service:8080 en Compose |
| `stock.timeout: 1s` | Degradación ante demora del servicio de stock |
| `grid.catalog.location` | Recurso configurable, por defecto `classpath:data/productos.csv` |
| Variables `SPRING_DATASOURCE_*` de Compose | H2 persistente en `/app/db/grid`, sin servidor adicional |
| `SPRING_SQL_INIT_MODE: always` en Compose | Inicializar también la base H2 en fichero |

El Dockerfile realiza una construcción multistage con Temurin 25 JDK y un runtime Temurin 25 JRE. El JAR incluye el frontal y el CSV; el proceso se ejecuta con UID/GID 10001, no como root. Maven compila el artefacto con `-DskipTests` durante la construcción de la imagen; la verificación completa se ejecuta por separado mediante `clean verify`.

## 11. Pruebas y cobertura

La suite incluye pruebas unitarias puras, pruebas de casos de uso con Mockito y pruebas de integración que utilizan el contexto de Spring, H2 y WireMock. Las pruebas de integración HTTP comprueban resultados y códigos de respuesta, no solamente el arranque del contexto.

| Clase de prueba | Comprobaciones principales |
| --- | --- |
| `GridTest` | Invariantes, límites, publicación, deduplicación e inmutabilidad |
| `SlotTest` | Prioridad, límites, candidatos duplicados y copia defensiva |
| `ProductTest` | Precio no negativo y orden de medios |
| `PublicationWindowTest` | Límites inclusivos/exclusivos, offsets y ventanas abiertas |
| `ResolvedGridTest` | Estados elegibles, índices, listas y posiciones no resueltas |
| `GridResolverTest` | Prioridad definitiva, unicidad, sustitutos, catálogo/stock, resultado vacío y hasta 300 candidatos distintos |
| `SaveGridServiceTest` | Validación en bloque, orden de desconocidos y resultado de persistencia |
| `ResolveGridServiceTest` | Ausencia de llamadas innecesarias, tiempos de publicación y resolución, disponibilidad desconocida |
| `ProductCsvReaderTest` | Cabeceras, comillas, UTF-8, moneda, precio y medios |
| `ProductCatalogPersistenceIntegrationTest` | Catálogo original, consultas parciales y más de un lote de importación |
| `GridPersistenceIntegrationTest` | Creación, reemplazo, orden, ventanas, máximos y concurrencia |
| `StockRestClientAdapterIntegrationTest` | Petición única, orden independiente, 5xx, timeout antes de las cabeceras y durante el cuerpo, conexión rechazada, respuestas inválidas o incompletas |
| `GridApiIntegrationTest` | PUT/GET completos con H2 y WireMock, 400/404/422/502, idempotencia, stock actual, degradación y cabeceras de caché |
| `FrontendIntegrationTest` | Rutas y recursos estáticos, estructura básica del HTML |

### Trazabilidad de las reglas críticas

| Requisito | Prueba representativa | Comprobación |
| --- | --- | --- |
| Prioridad definitiva | `GridResolverTest.shouldPreservePriorityEvenWhenAnotherAssignmentWouldFillMoreSlots` | No reasigna una posición anterior para maximizar el número de resultados |
| Tamaño máximo | `GridResolverTest.shouldResolveMaximumDistinctCandidatesWithLastCandidateEligible` | 60 posiciones, 300 candidatos distintos y sustituto final elegible |
| Validación previa | `SaveGridServiceTest.shouldReportAllUnknownIdsInFirstAppearanceOrderWithoutSaving` | Devuelve todos los IDs desconocidos en orden y no persiste |
| Creación y sustitución | `GridApiIntegrationTest.createsReplacesAndRepeatsDefinitionWithoutQueryingStock` | 201, 200, repetición y ausencia de llamadas al stock durante PUT |
| Publicación y previsualización | `GridApiIntegrationTest.distinguishesMissingAndUnpublishedBeforeCallingStock` | 404 diferenciados, límites y separación entre `at` y `resolvedAt` |
| Stock actual | `GridApiIntegrationTest.consultsCurrentStockOnEveryGet` | Dos consultas pueden resolver resultados diferentes sin reescribir la definición |
| Consulta de stock | `StockRestClientAdapterIntegrationTest.queriesDistinctIdsInFirstAppearanceOrderUsingOneRequest` | Una sola petición con deduplicación y orden original |
| Timeout | `StockRestClientAdapterIntegrationTest.timesOutBeforeOriginalThreeSecondDelayAndDoesNotRetry` | El mock tarda 3 s, la prueba admite margen de ejecución hasta 2,5 s y verifica `UNKNOWN` y una sola petición |
| Timeout durante el cuerpo | `StockRestClientAdapterIntegrationTest.timesOutWhileReadingPartialResponseBodyAndDoesNotRetry` | Servidor de prueba envía cabeceras y parte del JSON, retrasa el resto 3 s; se exige `UNKNOWN` para todos, una sola petición y retorno antes de 2,5 s |
| Respuesta de stock incompleta | `StockRestClientAdapterIntegrationTest.rejectsResponsesMissingRequestedIds`, `GridApiIntegrationTest.rejectsIncompleteStockResponseAsBadGateway` | Se distingue ausencia de información de stock agotado; se exige HTTP 502 en la API |
| Concurrencia | `GridPersistenceIntegrationTest.shouldReportOnlyOneCreationForConcurrentSavesOfSameGrid` | Dos escrituras concurrentes distinguen una creación de un reemplazo |
| Importación por lotes | `ProductCatalogPersistenceIntegrationTest.shouldImportCatalogAcrossMultipleBatches` | Procesa más de un lote de 500 productos |
| Caché HTTP | `GridApiIntegrationTest.preventsCachingResolvedAndMissingGrids` | Respuestas GET y 404 con `Cache-Control: no-store` |

Los contratos OpenAPI son los documentos de referencia. Los tests verifican manualmente estructuras JSON, códigos, campos y reglas representativas mediante MockMvc y las pruebas de stock verifican el protocolo con WireMock; no se utiliza un generador de código ni un validador automático de todo el esquema OpenAPI. Las pruebas del frontend comprueban las rutas, HTML y recursos estáticos, mientras que los flujos de interacción se han comprobado manualmente en el navegador.

Maven Surefire ejecuta JUnit 5; el agente de Mockito se copia a `target/test-agents` y se añade explícitamente a la JVM de pruebas junto con JaCoCo. Se evita así depender de la carga dinámica del agente y se mantiene la instrumentación de cobertura. `verify` genera el informe y comprueba una cobertura de líneas de al menos el 81 %, sin excluir clases de producción.

Informe HTML: `target/site/jacoco/index.html`. Datos exportables: `target/site/jacoco/jacoco.csv` y `jacoco.xml`. Los resultados de Surefire se encuentran en `target/surefire-reports/`.

### Cobertura de la revisión final

| Métrica | Cobertura | Elementos cubiertos |
| --- | ---: | ---: |
| Instrucciones | 98,33 % | 2.295 / 2.334 |
| Líneas | 98,20 % | 491 / 500 |
| Ramas | 91,00 % | 182 / 200 |
| Métodos | 99,21 % | 126 / 127 |
| Clases | 100 % | 40 / 40 |

Medición del informe JaCoCo del 29 de diciembre de 2026, posterior a la incorporación de las correcciones de la auditoría técnica. Los porcentajes se calculan a partir de los contadores del informe, con dos decimales. El dominio y los casos de uso mantienen el 100 % de cobertura de instrucciones y de las ramas existentes. La cobertura de líneas supera el umbral obligatorio del 81 %. La cobertura no sustituye la revisión funcional ni justifica pruebas artificiales de métodos de arranque. El informe generado mediante `clean verify` permite reproducir estas comprobaciones.

## 12. Seguridad, mantenibilidad y limitaciones

El ejercicio pide JUnit 5 y permite Java 25. Se ha conservado Spring Boot 3.5.16 para mantener la combinación gestionada con JUnit 5. Spring Boot 4.x gestiona JUnit 6 para su integración de testing; forzar JUnit 5 se apartaría de esa combinación soportada y añadiría un riesgo de compatibilidad innecesario para este ejercicio. Esta elección implica una limitación: Spring Boot 3.5 y Spring Framework 6.2 ya no disponen de mantenimiento OSS ordinario. Las actualizaciones compatibles de Tomcat, Jackson, Logback, SLF4J, Log4j, H2 y dependencias auxiliares se declaran en el POM; las bibliotecas de testing actualizadas permanecen fuera del runtime de la aplicación. La alternativa para producción sería utilizar una generación con soporte activo o disponer de mantenimiento comercial y revisar el requisito de testing con el cliente.

La inspección de dependencias de IntelliJ pasó de 28 avisos a 15 tras las actualizaciones de mantenimiento. El soporte OSS de Spring Boot 3.5 concluyó con [Spring Boot 3.5.16](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/); las [versiones de Spring Framework y su política de soporte](https://github.com/spring-projects/spring-framework/wiki/Spring-Framework-Versions) describen las alternativas de mantenimiento. Los avisos restantes corresponden principalmente a Spring y pueden incluir referencias repetidas a un mismo artefacto. El contador de una herramienta SCA no demuestra por sí solo ni explotabilidad ni ausencia de riesgo. No se han suprimido los avisos; se requiere analizar los rangos afectados, su uso real y las correcciones disponibles antes de exponer el servicio en producción. Los avisos de JPA sin datasource asociado, los selectores dinámicos y las rutas de reenvío del frontend no se han ocultado mediante supresiones. Los contratos y el CSV originales se preservan. Los scripts de Maven Wrapper generados para este proyecto se conservan sin cambios funcionales.

La aplicación no incorpora autenticación ni autorización, de acuerdo con el alcance del enunciado. Por ello, no se debe publicar directamente en una red no confiable. Los puertos de Compose se limitan a loopback, las consultas JDBC son parametrizadas, el contenedor backend usa un usuario no root y los datos de salida no se interpolan como HTML. El mock es un componente de demostración, no un servicio real de producción. Las imágenes del catálogo son ficticias. Para una explotación real se añadirían autenticación, autorización, límites de petición, observabilidad, gestión de secretos, escaneo de imágenes y una política de actualización y respuesta a vulnerabilidades.

## 13. Estado de entrega y alcance

El código implementa los dos endpoints, la persistencia de definiciones, las reglas de resolución y publicación, el stock simulado, las vistas obligatorias, la ejecución con Compose y los tests requeridos.

### Comprobaciones manuales realizadas

Estas comprobaciones se realizaron durante el desarrollo, antes de las últimas correcciones del protocolo de stock.

| Escenario | Resultado observado |
| --- | --- |
| Arranque con Docker Compose | Backend y servicio de stock accesibles; salud de WireMock correcta |
| Creación desde `/admin` y consulta desde la página inicial | `demo-grid`: tres productos (P001, P004 y P005), una posición sin resolver |
| Imágenes ficticias no disponibles | Se conservan nombre y precio de cada producto |
| Parrilla inexistente | La vista cliente muestra `Grid not found` |
| Reinicio tras la actualización de dependencias | La definición previamente guardada sigue disponible desde el inicio |
| `demo-stock-error` (posiciones P029 y P003) | Dos productos, cero posiciones sin resolver y stock sin confirmar en ambos |
| `demo-stock-timeout` (posiciones P030 y P003) | Dos productos, cero posiciones sin resolver y stock sin confirmar en ambos |

La duración percibida de la consulta con P030 fue aproximadamente un segundo; no se presenta como una medición instrumental. Para medirla de forma reproducible después de crear esa parrilla:

```powershell
curl.exe -s -o NUL -w "HTTP %{http_code} - Tiempo: %{time_total}s" http://localhost:8080/grids/demo-stock-timeout
```

La latencia observada corresponde al GET completo, no solamente al cliente HTTP de stock. El apartado 11 recoge la medición de cobertura posterior a las correcciones de la auditoría técnica; se puede reproducir mediante `clean verify`. No se declara una medición de carga a 300.000 productos ni una auditoría de seguridad exhaustiva.

No se han identificado requisitos funcionales deliberadamente omitidos. Las limitaciones anteriores distinguen el alcance del ejercicio de las condiciones de un servicio de producción y de las verificaciones que deben completarse sobre el commit final.

## 14. Control de versiones

El repositorio conserva el enunciado y recursos iniciales. El desarrollo se ha organizado en ramas de funcionalidad integradas en `evo`, con commits por bloques coherentes (configuración, dominio, casos de uso, persistencia, stock, REST, frontend, Docker, calidad y documentación). `main` se reserva para la entrega final verificada. `.editorconfig`, `.gitattributes` y `.gitignore` mantienen criterios de formato y evitan versionar artefactos de compilación o archivos locales del IDE.
