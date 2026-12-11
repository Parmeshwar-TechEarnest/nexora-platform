# Platform base

Paused for new modules. The active plan is [kernel-plan.md](kernel-plan.md). This file remains the description of the base and the modules already installed.

The product is four applications in one monorepo. Business modules are packages installed on the Core Platform after that platform can install an application it has never seen in code.

HR Service Delivery is the first business package. Installing it creates the HR case, the centers, the HR catalog, onboarding tasks, the employee profile and job history, lifecycle events, and letter templates. The older preview API remains in the code for instances that were installed before this package. IT Service Management is installed through an incident, a problem, a change, and a knowledge article: an employee reports an incident, the service desk groups shared incidents into one problem, asks one person to approve a change, and publishes an article the employee can read. CMDB is installed through a configuration item and a relationship: the service desk records a piece of equipment and links one item to another. IT Asset Management is installed through a hardware asset and a software asset: the service desk records a laptop and a product such as an office suite, and marks each one in use or retired. IT Operations Management is installed through one operational event: the service desk records that something happened to a piece of equipment and links that event to the configuration item. Customer Service is installed through one customer case: the service desk records a request from a customer. Security Operations is installed through one security case: the service desk records a security concern. GRC is installed through one risk: the company records a risk it needs to watch. The later products stay in the order below.

## What “complete” means

The base is complete when we can define a new application as data and install it on a customer instance without changing the platform code.

The install creates the application’s tables, columns, choices, forms, lists, roles, access rules, catalog items, flows, notifications, and SLAs. A person in that instance then creates and reads records through the same screens and the same API every application uses.

If a new application needs a new platform table, a new field type, or a change to sign-in, access, or install, the base is not finished yet.

## Architecture

Four applications, one ecosystem. Each one deploys on its own once its API is stable. They stay in this repository until a team or an operations need makes a separate repository worth the split. Java 21 and Spring Boot serve each API. React, TypeScript, and Vite serve each screen. PostgreSQL stores the data. Flyway applies schema changes. Sign-in is a session cookie.

| Application | Who uses it | What it owns |
| --- | --- | --- |
| Instance Manager | Our platform administrators | Customers, subscriptions, instances, and the control plane |
| Core Platform | Every customer instance | The engines: identity, dictionary, records, forms, lists, access, task, audit, and the APIs the other applications call |
| Admin Workspace | The customer’s administrators | People, groups, roles, access rules, application install, and instance settings, through Core Platform APIs |
| Developer Studio | Developers and advanced administrators | Application scope, table, field, form, list, and workflow design, through Core Platform APIs |

Developer Studio and Admin Workspace do not open a customer database. They call the Core Platform. A customer application does not read another customer’s database.

Two databases:

| Database | Used by | Holds |
| --- | --- | --- |
| Control plane | Instance Manager | Customers, instances, subscriptions, which database belongs to which instance |
| Customer instance | Core Platform and the packages installed there | People, dictionary, records, and that customer’s configuration |

Each customer environment (production, development, test) gets its own customer database. Instance Manager creates that database and the first admin. A developer run still starts the temporary database, with an instance id on each row. A live run uses the profile `live`: it reads the external database and the operator account from the live configuration, and it does not start the temporary database. On 30 Nov 2026 that run was http://localhost:5173 against PostgreSQL at localhost port 5433. Harbor Production and case HRC0001001 were still there after the API restarted. One database still holds every instance. Splitting the control plane from the customer database remains part of finishing Instance Manager.

Today one API and one screen set contain the first Instance Manager, the Core Platform engines through rules, flows, approvals, notifications, SLAs, update sets, and row imports, and the first Admin Workspace and table designer. Those screens stay until the Core Platform API is the contract. Then Admin Workspace and Developer Studio become their own front ends on that API.

Business modules do not get their own runtime. The package installer creates real tables from the dictionary. The dictionary stays the description of those tables. Records are rows in the tables the installer created. Table names are ours. We do not copy another product’s table names.

Instance Manager features that wait until a customer needs them: start and stop, suspend, backups, regions, resource monitoring, and deployment history. Package versions and each instance carry a release track (STABLE or EARLY); upgrades apply only versions on that track and write upgrade history. The first Instance Manager creates the customer, the subscription, the production instance, a development instance, a UAT instance for that same customer, and the first admin on each instance.

## The service a company buys

Any company takes the service the way a platform customer does. We are the operator. The company is the customer. Their employees are users of their production instance. A module is a package on that instance, turned on by the subscription. It is not a separate system and it is not a separate instance.

### What we give each company

| They receive | What it is |
| --- | --- |
| A customer record | Their company, held in our control plane |
| A subscription | The products they bought. A product they did not buy cannot be installed |
| Production | The live instance. All of their employees work here |
| Development | A second instance for the same customer and the same subscription. Admins design forms, flows, catalog items, and access here |
| UAT | A third instance for the same customer and the same subscription. A pilot group rehearses a change here before it reaches everyone |
| The first admin on each instance | The person who then creates people, groups, and roles |
| The platform on every instance | Sign-in, people, groups, roles, tables, forms, lists, access, tasks, catalog, flows, approvals, notifications, service levels, system properties, update sets, and the record API |
| Each subscribed package | The prebuilt tables, roles, forms, lists, and starter flows for that product |
| Employee Center | The employee front door on the production instance. It is a portal, not another instance |

Development and UAT both exist. Each is a copy for the same customer and the same subscription, with its own data. A copy is created from the production instance. Employee Center is a set of pages on production that shows the catalog items that person is allowed to request. IT requests, HR requests, and later requests from other packages appear there because they are installed on the same instance.

A company with several sectors stays on one production instance. Sectors are departments, groups, and roles. A second production instance is created only when a part of the company must keep separate data, or when a region must keep its data in another location.

The usual contract is one production instance, one development instance, and one UAT instance. More copies are extra instances for the same customer, not a new subscription.

### How we hold that company

Our operators work in Instance Manager. That application holds the customer, the subscription, and the list of instances. It does not hold their cases or their assets.

Each instance has its own data: people, configuration, and records. Production data is not the same rows as development or UAT. Configuration moves from development to UAT, and then to production, through an update set. Cases, assets, and other business rows stay where they were created.

Our staff run the instances. The customer’s admins run the people and the processes inside them. A customer admin never opens another customer’s instance. An employee signs in to production only.

### What is already built, and what the customer configures

**On the platform, before any business package**

- The customer, the subscription, and the instances
- People, groups, and roles
- Tables, fields, forms, lists, and access rules
- Tasks, comments, work notes, attachments, and history
- The service catalog, flows, approvals, notifications, and service levels
- System properties for an instance, including the address notifications are sent from. An update set carries a property change with the other configuration
- Update sets, so a change made in development can be imported to UAT and then to production
- The record API and import sets, so rows can be loaded into a table

**Inside each product package, when that product is installed**

- The package’s tables, for example an incident, a change, an HR case, or an asset
- The package’s roles, forms, lists, and starter flows
- Starter catalog items that Employee Center can show

**What the customer’s admins configure after install**

- Departments, groups, and who is an employee, an agent, or a manager
- Catalog items, the questions on them, and who fulfills them
- Assignment, approvals, and service-level clocks
- The words, choices, and layout of the forms
- The topics on Employee Center for each sector
- Connections to their identity system, email, and other systems
- Their own data: employees, locations, equipment, and contracts

Two sectors can share one process and still have different catalog items and different assignment groups. That is configuration. A new product later is another line on the same subscription, installed on the same three instances, tried in development, rehearsed in UAT, then opened in production.

## How we reach that service

The base is finished first, so a package can be installed without a platform change. Then the three instances and the employee front door become the offer. Then the business packages are added one at a time. The platform is not reopened for each package.

| Step | We can offer |
| --- | --- |
| 1. Finish the base | A fresh instance can install an application it has never seen in code |
| 2. UAT instance | Done. The same customer can have production, development, and UAT |
| 3. Admin Workspace and Developer Studio | Customer admins and builders use the platform API, each with their own screens |
| 4. IT Service Management | Installed: an employee reports an incident, the service desk groups incidents into a problem, one person approves a change, and employees read a published article |
| 5. Employee Center | Employees request services from the production instance |
| 6. CMDB, then IT Asset Management | Installed: one configuration item and a relationship. IT Asset Management records a hardware asset and a software asset, and marks each one in use or retired |
| 7. IT Operations Management, then Customer Service | Installed: one operational event linked to the configuration item, and one customer case |
| 8. Security Operations, GRC, then Strategic Portfolio | Installed: one security case, and one risk. Demands and projects follow |

Standard columns on every business table:

| Column | Purpose |
| --- | --- |
| id | Permanent identifier for the row |
| instance_id | The customer instance that owns the row |
| created_at, created_by | Who created it, and when |
| updated_at, updated_by | Who last changed it, and when |
| update_count | How many times the row has been saved |
| active | Whether the row is still in use |

The task table adds the columns every case-style application needs:

| Column | Purpose |
| --- | --- |
| number | Human number, with a prefix owned by the application |
| state | Open, in progress, closed, and the choices the application adds |
| priority | Priority choice |
| assignment_group | Group that owns the work |
| assigned_to | Person doing the work |
| short_description | One-line summary |
| description | Full request |
| opened_by | Person who created the record |
| opened_for | Person the record is for |
| opened_at, closed_at | When it started and when it finished |
| parent_id | Parent task, used by onboarding and by request tasks |

HR cases, incidents, changes, and security cases extend this task. They add their own columns. They do not invent a second way to store a case.

## Platform tables

These tables are the base. Business applications add their own tables on top. They do not replace this list.

### Customers and instances

| Table | Holds |
| --- | --- |
| customer | The company we sold to |
| subscription | The products that customer bought |
| subscription_product | One row per product on that subscription |
| instance | A production, development, or test instance of that customer |
| operator_user | Our own Instance Manager users |

### People

| Table | Holds |
| --- | --- |
| person | Name, email, username, password, active flag, manager |
| user_group | A named group inside one instance |
| role | Admin, employee, agent, and the roles an application adds |
| group_member | People in a group |
| person_role | Roles given directly to a person |
| group_role | Roles given to a group and inherited by its members |

### Dictionary and screens

| Table | Holds |
| --- | --- |
| application | An installable package inside one instance |
| table_definition | A table: name, label, which table it extends |
| field_definition | A column: type, label, required, position |
| choice | Allowed values for a choice field |
| form_layout | The form for a table |
| form_section | A section on that form |
| form_field | A field placed in a section |
| list_layout | The columns, sort, and filter for a list |
| related_list | Records related to the one on the form |

Field types the base supports: text, number, date, date and time, true/false, choice, reference to another table, and journal. Journal is the type used for comments and work notes.

### Work records

| Table | Holds |
| --- | --- |
| task | The shared work record |
| journal_entry | A comment or a work note on a record |
| attachment | A file linked to a record |
| audit_entry | The old value and the new value of a changed field |
| import_set | A named load of rows onto one dictionary table |
| import_row | One staged source row waiting to be loaded |
| import_column_map | A source column mapped onto a target field |
| import_result | The outcome of one staged row, including each failure |
| system_property | A named setting for one instance, such as the notification address |

### Access

| Table | Holds |
| --- | --- |
| access_rule | Who may create, read, write, delete, or run something |
| access_condition | The row condition, such as “opened for me” or “assigned to my group” |

An access rule names a table, a field, or a row condition, an operation, and a role or a group. Evaluation order is table, then field, then row. At the table, a matching deny refuses; otherwise a matching allow permits; otherwise an admin may act; otherwise the operation is refused. At the field, the table must already permit, and a matching field deny hides or blocks that field. At the row, the table must already permit; with no row rules every row is open; a matching row deny refuses; otherwise a matching row allow is required. List and read apply the same row rules as SQL predicates.

### Automation

| Table | Holds |
| --- | --- |
| business_rule | A check or a change that runs when a record is saved |
| flow | A definition: steps, waits, and conditions |
| flow_run | One run of a flow for one record |
| approval | A requested approval and its decision |
| notification | Who is told, on which event, with which template |
| sla_definition | The clock, the schedule, and when the clock pauses |
| sla_instance | The clock running on one record |
| scheduled_job | Work the platform runs on a timetable; failed daily runs can retry the same day, an admin can run now, and each job keeps recent run history with success or failure |
| domain_event | Something that happened, for flows and notifications to consume |

### Catalog

| Table | Holds |
| --- | --- |
| catalog | A named catalog inside an application |
| catalog_item | Something a person can request |
| catalog_variable | A question on that item |
| request | The submitted request, stored as a task |
| request_task | Fulfillment work under that request, stored as a task |

### Packages and promotion

| Table | Holds |
| --- | --- |
| package_version | A version of an application package |
| installation | Which version is installed on which instance |
| update_set | A captured set of configuration changes |
| update_set_change | One dictionary, form, list, access, flow, or catalog change inside that set |

## Base stories

The stories are the build order. A story is finished only when its acceptance checks pass. Tasks are added under a story when that story is picked up.

### B1. Customer, subscription, and instance

**Status:** Done. The operator creates a production instance with the customer and the subscription, then a development instance and a UAT instance for that same customer. A copy is created from production. Configuration moves with an update set, and business rows stay on the instance where they were created.

As an operator, I create a customer, the products they bought, a production instance, and the first admin, so that the customer has a private place to work.

**Accepted when**

- The operator records the customer, the instance, the admin, and at least one licensed product.
- The admin can sign in only to that instance.
- An unlicensed product cannot be installed.
- A record from another instance returns not found.

### B2. People, groups, and roles

**Status:** Done. An admin creates people and groups, and assigns Admin, Employee, or HR agent to a person or a group. The next request uses those roles. Sign-in asks for the instance, the username, and the password, so the same username can exist on another instance. An inactive person cannot sign in. An employee cannot manage people or groups.

As a customer admin, I create people, groups, and roles, so that every later application can ask “who is this person and which groups are they in?”

**Accepted when**

- The admin creates a person with name, email, username, password, active flag, and manager.
- The admin creates a group and adds people from the same instance.
- The admin assigns a role to a person or to a group.
- The signed-in person receives the roles on their user and the roles on their groups.
- An inactive person cannot sign in.
- The same username can exist in another instance. Sign-in asks for the instance, the username, and the password.
- An employee cannot open the people or group screens.

### B3. Dictionary

**Status:** Done. An admin defines a table, the table it extends, and fields of every supported type. Choice fields keep a list of values. A reference field points at another table in the same instance. A journal field stores comments or work notes. Saving the definition creates a real database table with the standard columns. Adding a field adds a column and leaves existing rows in place. A table from another instance is not found. A table can extend another table in the same instance. The shared task table comes later.

As a customer admin, I define a table and its fields, so that an application can store records without a platform code change.

**Accepted when**

- The admin creates a table, chooses the table it extends, and adds fields of every supported type.
- A choice field has a list of values.
- A reference field points at one other table in the same instance.
- A journal field is available for comments and for work notes.
- Saving the definition creates the real database table and columns, including the standard columns.
- A second save adds a new column without destroying existing rows.
- The table is visible only inside its instance.

### B4. Forms, lists, and related lists

**Status:** Done. An admin places fields into named sections, chooses the list columns, and sets the sort and filter. A reference field can show a related list of records that point back at the open record. The form and the list are built from those definitions. Required fields and choice values are still checked on save.

As a customer admin, I arrange the form and the list for a table, so that users see the fields the application intends.

**Accepted when**

- The admin places fields into named sections and sets the order.
- The admin chooses list columns, the sort, and a filter.
- A reference field can show a related list of records that point back at this one.
- The form and the list are generated from those definitions.
- Required fields and choice values are enforced on save.

### B5. Task, journal, attachments, and history

**Status:** Done. A table that extends Task receives a number from its own prefix and counter. The row stores state, priority, assignment group, assigned person, short description, description, opened by, opened for, and parent. A comment is visible to the requester. A work note is visible to an admin, the assigned person, or a member of the assignment group. A user can attach a file and open it later. Each saved change records the field name, the old value, and the new value. Two applications can extend Task and keep their own extra columns.

As any application, I store work on the shared task, so that a case, an incident, and a request all have a number, a state, an assignee, comments, and history.

**Accepted when**

- A table that extends task receives a number from its own prefix and counter.
- The row stores state, priority, assignment group, assigned person, short description, description, opened by, opened for, and parent.
- A comment is visible to the requester. A work note is visible to people allowed to work the record.
- A user can attach a file to the record and open it later.
- Each saved change writes the field name, the old value, and the new value.
- Two applications can extend task without sharing their extra columns.

### B6. Access rules

**Status:** Done. An admin can allow or deny create, read, write, delete, or execute for a role or a group. A row rule can limit that to records opened for the person, to records whose assignment group is one of their groups, or to shared field conditions. Evaluation runs table, then field, then row. A matching deny wins. With no table allow the operation is refused, except an admin may act when no table rule matches. List and read apply row rules as SQL predicates. A hidden field is left off the form and out of the API response. A record the person must not know about is returned as not found.

As a customer admin, I write access rules for a table, a field, and a row, so that the screen and the API allow the same operations.

**Accepted when**

- A rule names create, read, write, delete, or execute.
- A rule can allow or deny a role or a group.
- A row rule can say “opened for me”, “assignment group is one of my groups”, or shared field conditions.
- Evaluation order is table, then field, then row.
- No table allow rule means the operation is refused, except an admin may act when no table rule matches.
- A deny rule wins over an allow rule at the same level.
- A hidden field is removed from the form and from the API response.
- A forbidden record returns not found when the person should not know it exists.
- List and read apply the same row rules as SQL predicates.

### B7. Application packages

**Status:** Done. An operator publishes a package version. A customer admin installs it when the product is on the subscription and that version is not already installed. Install creates the tables, fields, form, list, roles, and access rules, and stores the catalog items, flows, notifications, and SLAs as definition rows. A later version adds columns and definitions and leaves existing rows in place. Before install, other users do not see the application. After install, a user sees it when they hold one of its roles.

As an operator, I publish an application package. As a customer admin, I install a licensed version of it, so that the instance gains that application’s tables and roles in one action.

**Accepted when**

- A package version lists its tables, fields (including a reference to an earlier table in the package), forms, lists, related lists, roles, access rules, catalog items, flows, notifications, and SLAs.
- Install runs only when the product is on the subscription and the version is not already installed.
- Install creates the real tables and the definition rows inside that instance.
- Uninstall is not required for the base to be complete. Upgrade from one package version to the next adds columns and definitions without deleting rows.
- Before install, users do not see the application. After install, users with the right role do.

### B8. Catalog, request, and fulfillment

**Status:** Done. A package defines a catalog, the questions on an item, and the fulfillment tasks. Submitting an item creates a request task and one fulfillment task for each definition. The requester sees the request and its comments. The assignment group sees the fulfillment task and its work notes. A second package adds an item without a new Java class. The HR catalog is four items shipped in the HR Service Delivery package.

As an application package, I ship catalog items, so that an employee can submit a request and the right group receives fulfillment tasks.

**Accepted when**

- A package can define a catalog, an item, and the questions on that item.
- Submitting an item creates a request task and one fulfillment task for each fulfillment definition.
- Both are tasks, with numbers and the shared task fields.
- The requester sees the request and its comments. The assignment group sees the fulfillment task and its work notes.
- Another application can add a catalog item without a platform code change.

### B9. Rules, flows, approvals, notifications, and SLAs

**Status:** Done. A package can reject a save or set a field before the row is stored. A flow can wait for an approval, create a task, and send a notification. The approval records who was asked, the decision, and the time. The notification is stored for the recipient and shows whether email was sent. Email is sent when mail is configured, and the in-app notification remains when it is not. An SLA starts on a condition, pauses on a condition, and records the breach time; due breaches are marked on the platform tick and when clocks are opened. The flow creates the task through the same record API a person uses, so access rules still apply.

As an application package, I ship the behavior of a record, so that saving a case can validate it, ask for approval, notify someone, and start a clock.

**Accepted when**

- A business rule can reject a save or set a field before the row is stored.
- A flow can wait for an approval, create a task, and send a notification.
- An approval records who was asked, the decision, and the time.
- A notification is stored for the recipient and can be delivered by email when email is configured. The in-app notification exists even when email is not configured.
- An SLA starts on a condition, pauses on a condition, and records breach time. Due breaches are marked on the minute tick and when clocks are opened, without requiring another save.
- A notification shows whether email was sent or the message stayed in-app only.
- The flow uses the same API as a user, so access rules still apply.

### B10. Development instance and promotion

**Status:** Done. An operator creates a development instance for the same customer and the same subscription. An admin captures dictionary, form, list, access, flow, and catalog changes into an update set and imports that set into the production instance. Import refuses a change whose target table does not exist, and it refuses an update set from another customer.

As a customer admin, I change configuration in a development instance and promote it to production, so that a form change is not typed in by hand a second time.

**Accepted when**

- The operator can create a development instance for the same customer and the same subscription.
- The admin captures dictionary, form, list, access, flow, and catalog changes into an update set.
- The update set can be imported into the production instance of the same customer.
- Import refuses a change whose target table does not exist.
- An update set from another customer is refused.

### B11. Files, imports, and the record API

**Status:** Done. Every dictionary table is listed, read, created, and updated through one record API, and that API uses the same access rules as the screen. Global search finds text and choice values with SQL under those same table and row rules, capped so one table cannot fill the result alone. An import set stages rows, maps source columns onto the target table, and writes a result row for each failure. Attachments stay with the record and are refused when the person cannot read it.

As an integrator, I create and read records through one API, and I can load rows through a staging table, so that applications do not each invent an integration.

**Accepted when**

- Every dictionary table has list, read, create, and update operations on one record API.
- The API applies the same access rules as the screen.
- An import set lands in a staging table, maps columns onto a target table, and writes a result row for each failure.
- Attachments are stored with the record and are refused when the person cannot read the record.

### B12. The base exit test

**Status:** Done. The package is defined entirely as data in `BaseExitTest`, installs on two customers, and no Java class carries its name. The test found two gaps in the package format, and both are now closed once for every later package: a package field can reference an earlier table in the same package, and a package table can carry related lists.

What the test proves, stated exactly:

- Visitor log extends task. Host is a second package table. A visit points at its host through a reference field, and the host record shows a related list called Previous visits.
- A receptionist (package role) creates hosts and visits and updates a visit. An employee reads only the visits opened for them, gets 404 for another person’s visit, and gets 403 when creating or editing.
- “Expect a visitor” creates a request task and one fulfillment task for the Front desk group. A receptionist in that group sees it, and an employee outside the group does not.
- The flow on create notifies the person in Opened for. The SLA runs on a business schedule with a duration of 480 minutes, which is one business day of eight working hours.
- A second customer installs the same package and sees no hosts, no visits, and no notifications from the first. The first customer’s table id returns 404 there.

As the team, we install a small package that the platform has never seen in code, so that we prove a real application no longer needs a platform change.

**The package**

- A table called Visitor log that extends task.
- Fields for visitor name, host, visit date, and a choice of status.
- A form, a list, and a related list of previous visits for the host.
- Roles for receptionist and employee.
- Access rules: an employee reads their own visits; a receptionist reads and writes the queue.
- One catalog item, “Expect a visitor”, which creates a visitor task.
- One flow: on create, notify the host.
- One SLA: a visit request breaches if it is still open after one business day.

**Accepted when**

- The package is installed from its definition onto a fresh instance.
- No Java class is added for Visitor log.
- A receptionist and an employee complete the story on the generated screens.
- The same package installs on a second customer without seeing the first customer’s rows.
- IT Service Management, CMDB, IT Asset Management, IT Operations Management, and Security Operations are still not built. HR Service Delivery now installs from its package.

## Order of work

1. Keep B1 as it is.
2. B2 through B12 are done. The visitor package passed as the exit test.
3. The base gate is passed. The base is complete.
4. The UAT instance is done. Production, development, and UAT are the three copies a company receives.
5. HR Service Delivery is installed through the employee record: HR case, centers, the HR catalog, onboarding tasks, one profile per person, job history, hire, transfer, leave, offboarding, and generated letters. Continue this package only when a company asks for the next HR depth.
6. Admin Workspace and Developer Studio are split on the shared API. Work opens records; Admin manages people, install, and settings; Studio configures tables. The other products stay in the order below.

## Build order

| Order | Application | Priority |
| --- | --- | --- |
| 1 | Core Platform | Base complete. B12 passed. |
| 2 | Instance Manager | UAT instance added. A new company can use a dedicated PostgreSQL database for business records; existing shared companies stay on the shared database. |
| 3 | Admin Workspace | Done. People, groups, install, and instance settings use the Admin shell. |
| 4 | Developer Studio | Done. Dictionary design (fields, forms, lists, access, UI policies, import) uses the Studio shell and `/studio/tables/:id`. Work opens records only. |
| 5 | IT Service Management | Installed: one incident, the service desk, the catalog item Report something broken, a problem that groups those incidents, a change that one person approves, and a published knowledge article. |
| 6 | Employee Center | The employee front door on the production instance, after the first catalog exists. |
| 7 | CMDB, then IT Asset Management | Installed: a configuration item, a relationship, a hardware asset, and a software asset. The service desk marks an asset in use or retired. |
| 8 | IT Operations Management, Customer Service | Installed: one operational event linked to the configuration item, and one customer case. |
| 9 | Security Operations, GRC, Strategic Portfolio | Installed: one security case, and one risk. Demands and projects follow. |

## Applications after the base

Each business application is a package. A case-style package adds tables that extend task, plus roles, access rules, catalog items, flows, notifications, and SLAs. Employee Center is the portal package: pages on the production instance, not another set of case tables.

| Order | Application | What the package adds |
| --- | --- | --- |
| 1 | IT Service Management | Installed: an incident reported to the service desk, a problem that groups those incidents, a change that one person approves, and a knowledge article employees can read once it is published |
| 2 | Employee Center | The employee pages on the production instance. They list the catalog items that person may request. Later packages add their items to the same pages |
| 3 | CMDB | Installed: one configuration item for a piece of equipment, and a relationship that links one item to another |
| 4 | IT Asset Management | Installed: one hardware asset with an asset tag, and one software asset with a publisher. The service desk marks each one in use or retired |
| 5 | IT Operations Management | Installed: one operational event that names the piece of equipment and links it to the configuration item |
| 6 | HR Service Delivery | Installed: HR case, centers, HR catalog, onboarding tasks, one employee profile with job history and status, lifecycle events, and letter templates |
| 7 | Customer Service | Installed: one customer case that names the customer and the request |
| 8 | Security Operations | Installed: one security case that records the concern |
| 9 | GRC | Installed: one risk that names the impact the company needs to watch |
| 10 | Strategic Portfolio | Demands and projects on the same platform |

## Held until a package or a customer need forces them

A public store of third-party packages. A full drawing surface for flows. Discovery of a customer’s network. A separate analytics product. A mobile agent with offline storage. A process that runs inside the customer’s private network. Certified government or health hosting.

These are later platform additions or later packages. They are not required for B12, and they are not a reason to reopen the base while the first applications are being installed.
