# First live release

Paused. The active plan is [kernel-plan.md](kernel-plan.md). Harbor and the modules already installed stay. New stories in this file wait until the kernel plan is finished.

The platform base in [platform-base.md](platform-base.md) is finished first. IT Service Management is the first business package after that. This file is HR Service Delivery, which comes after IT Service Management, CMDB, and IT Asset Management. The stories below stay valid for that application. They are not the next work.

The plan from an empty customer to a deployed product. Harbor can be created, licensed, and staffed. Their employee can request an employment letter. Their HR agent can work it. One onboarding can be started. Everything after that is a later release.

Six milestones. Eighteen user stories. HR Service Delivery is the only application in this release.

A rehearsal named Harbor passes on a server we run: create the customer, give them HR Service Delivery, add an employee and an HR agent, install the application, submit one employment verification, and start one onboarding. ITSM, CMDB, ITAM, ITOM, and the other suites are named later.

## Architecture we lock for this release

One application, two doors inside it. Instance Manager is our door. The customer instance is their door. The same deployable serves both, and every customer row carries the instance it belongs to. Java 21 and Spring Boot own the API. React, TypeScript, and Vite own the screens. PostgreSQL stores the data. Flyway owns schema changes. Sign-in is a session cookie.

| Layer | Responsibility | v1 choice |
| --- | --- | --- |
| Operator | Customer, subscription, instance, first admin | Instance Manager, already started |
| Identity | Users, groups, roles inside one instance | Admin, employee, HR agent |
| Access | Who may see a case, a comment, or a work note | Own cases for employees; HR queue for agents |
| Application package | Install only a licensed product | HR Service Delivery is the only installable package |
| HR case | Number, state, requester, assignee group, notes | Built on one shared case shape |
| Database | Durable data for the deployed system | One PostgreSQL database, instance id on every business row |
| Delivery | Someone other than a developer laptop can use it | API plus web app, migrations applied on startup |

One database per instance remains the later operating model. This release keeps one PostgreSQL database and refuses any request that crosses an instance. Redis, a message queue, and a split into many services stay out of this release.

Roles in this release are only these three:

| Role | What that person can do |
| --- | --- |
| Admin | Staff the instance, install a licensed application, and see every HR case in the instance, including work notes. |
| Employee | Submit a catalog request, see their own cases, and read and write comments. |
| HR agent | See the HR queue, change case state, write comments and work notes, and start onboarding. |

A person can hold more than one role. A role on a group applies to every member of that group.

## How to read a story

Each story has the person, the result, the rules that make it accepted, and where it stands today. Tasks get added under a story when that story is picked up. Open stories are the remaining path to the Harbor rehearsal.

## Milestone 0. Write the base down

This file is the user-story document for the release. The other five documents are still to be written from it: architecture note, v1 scope, data model, deployment note, and the Harbor rehearsal script. No new product behavior starts until those five exist.

## Milestone 1. We can open a customer

### US-1. Register a customer and their first admin

**Status:** Done

As an operator, I register a customer, the products they bought, a production instance, and the first admin, so that the customer can sign in to their own instance.

**Who:** Operator, signed in at Instance Manager.

**Steps**

1. The operator enters the customer name, the instance name, the admin’s name, username, and password, and ticks at least one product.
2. The products are HR Service Delivery, IT Service Management, CMDB, IT Asset Management, and IT Operations Management.
3. The system creates the customer, the subscription, the instance, and an admin user on that instance.
4. The admin signs in on the customer sign-in page and sees that instance’s name.

**Accepted when**

- The password is at least 8 characters.
- The instance name becomes a unique slug. A second instance with the same name is refused.
- The admin username is stored for that instance. Until US-7, it is also unique across customers.
- The subscription contains only the ticked products.
- The new admin’s home is the application list for that instance.
- A wrong password is refused. A signed-out person cannot open Instance Manager or the customer home.

### US-2. See customers, instances, and subscriptions

**Status:** Done

As an operator, I see each customer, their instance, and their subscription, so that I know what we have already opened.

**Who:** Operator.

**Accepted when**

- The list shows customer name, instance name, admin username, and the product codes on the subscription.
- A customer created in US-1 appears on that list without a restart.
- A signed-out person, and a customer admin, cannot open this list.

### US-3. Install only what was bought, and stay inside the instance

**Status:** Done

As a customer admin, I install a product only when it is on the subscription, so that we cannot turn on an application we did not buy. As any person, I cannot open another customer’s records.

**Who:** Customer admin, and any signed-in person.

**Accepted when**

- The admin sees all five products.
- A licensed product that can be installed shows Install. In this release that product is HR Service Delivery.
- A licensed product that is not built yet shows “In the subscription” and the install is refused.
- A product left off the subscription shows “Not in the subscription” and the install is refused.
- An employee sees a product only after it is installed.
- A case, a table, a user, or a group that belongs to another instance returns not found, even when the identifier is known.

## Milestone 2. The customer can staff the instance

This is the missing base. HR Service Delivery sits on these people.

### US-4. Create a person

**Status:** Open

As a customer admin, I create a person with a name, an email, a username, and an active flag, so that they can sign in to this instance.

**Who:** Customer admin.

**Steps**

1. The admin opens People on their instance.
2. The admin enters display name, email, username, and a starting password, and leaves the person active.
3. The person signs in on the customer sign-in page and lands on their home.

**Accepted when**

- Name, email, username, and password are required. The password is at least 8 characters.
- The email must look like an email address.
- The new person belongs to the admin’s instance only.
- An active person can sign in. An inactive person is refused at sign-in, and an existing session for that person ends on the next request.
- The admin can turn a person inactive and back to active.
- An employee and an HR agent do not see the People screen.
- The person does not appear in another customer’s People list.

### US-5. Create a group and its members

**Status:** Open

As a customer admin, I create a group and add people to it, so that access and HR work can follow the team instead of a single person.

**Who:** Customer admin.

**Steps**

1. The admin creates a group with a name, for example “HR General”.
2. The admin adds one or more people from this instance.
3. The admin opens the person and sees the group. The admin opens the group and sees the people.

**Accepted when**

- The group name is unique inside the instance, ignoring letter case.
- A person from another instance cannot be added.
- Removing a person from the group updates both screens.
- Empty groups are allowed.
- An employee and an HR agent can see the names of groups they belong to. They cannot create a group or change its members.

### US-6. Give a role to a person or a group

**Status:** Open

As a customer admin, I give a person or a group a role of admin, employee, or HR agent, so that the product knows what that person is allowed to do.

**Who:** Customer admin.

**Steps**

1. On a person, the admin ticks one or more roles.
2. On a group, the admin ticks one or more roles.
3. A member of that group signs in and receives those roles in addition to any role ticked on the person.

**Accepted when**

- The only roles are admin, employee, and HR agent.
- The first admin created with the instance keeps the admin role.
- A person with no direct role and no group role cannot use the HR portal. The home tells them that no role has been assigned.
- An HR agent does not see People, groups, or the install button.
- An admin still sees the application list and can install a licensed product.
- Changing a group’s role changes the next request for its members. No restart is required.

### US-7. Usernames belong to the instance

**Status:** Open

As a customer, the usernames in my instance are my own, so that another customer can have a person with the same username.

**Who:** Any person signing in, and the customer admin creating a person.

**Steps**

1. Harbor has a person named `alex`.
2. Pike also has a person named `alex`.
3. Each person signs in with their instance slug and their username.

**Accepted when**

- The customer sign-in page asks for the instance slug, the username, and the password.
- `harbor` plus `alex` opens Harbor only. `pike` plus `alex` opens Pike only.
- Creating `alex` in Harbor is refused when Harbor already has `alex`. The same username is accepted in Pike.
- Instance Manager keeps its own operator sign-in and does not ask for a customer instance.
- A wrong instance slug is refused with the same message as a wrong password.

## Milestone 3. Access matches the job

### US-8. An employee sees their own requests

**Status:** Partial. An employee already sees cases they opened, and work notes are left off that response. The story is finished when this follows the employee role from US-6, including cases opened for them by HR.

As an employee, I see my own requests and the comments on them, so that I can follow my HR case without seeing anyone else’s.

**Who:** A person whose effective role is employee.

**Accepted when**

- The list shows cases where this person is the requester, whether they opened the case or HR opened it for them.
- Opening one of those cases shows the subject, description, state, number, and comments.
- The response does not include work notes.
- The address of another person’s case returns not found.
- The employee does not see a state control or a work-note box.

### US-9. An HR agent works the queue

**Status:** Open

As an HR agent, I see the HR queue, take a case, and write work notes, so that the employee gets a reply and the private notes stay with HR.

**Who:** A person whose effective role is HR agent. An admin can do the same.

**Steps**

1. The agent opens HR Service Delivery and sees the queue of cases for this instance.
2. The agent opens the employment-verification case.
3. The agent sets the state to in progress and adds a work note.
4. The employee opens the same case, sees the new state, and adds a comment.
5. The agent sees the comment and still sees the work note.

**Accepted when**

- The queue includes ordinary HR cases and confidential employee-relations cases.
- Another employee does not see a confidential case they did not open.
- States are open, in progress, and closed.
- A work note is stored separately from a comment.
- The employee’s case screen and the employee’s API response contain the comment and omit the work note.
- An employee who posts a work note is refused.
- The agent cannot open People or install an application.

### US-10. Nothing crosses an instance

**Status:** Partial. Tables and HR cases already stay inside the instance. The story is finished when users and groups from US-4 and US-5 obey the same rule.

As a person in one instance, I cannot open users, groups, or cases from another instance, so that Harbor and Pike stay separate.

**Who:** Any signed-in customer person.

**Accepted when**

- A copied address for another instance’s user, group, case, or table returns not found.
- Search and lists never include the other instance’s rows.
- The sign-in from US-7 is what chooses the instance. The person cannot switch instance without signing in again.

## Milestone 4. HR Service Delivery, the first application

### US-11. Install HR Service Delivery

**Status:** Done

As a customer admin, I install HR Service Delivery when it is licensed, so that our people get the HR catalog and our HR groups exist.

**Who:** Customer admin. The subscription from US-1 includes HR Service Delivery.

**Accepted when**

- Install creates four catalog items: employment verification letter, payroll question, personal data change, and a confidential employee-relations concern.
- Install creates the groups HR General, HR Payroll, and HR Employee Relations when those names are not already there.
- Case numbers for that instance start at HRC0001001.
- Installing a second time is refused.
- Before install, an employee who opens HR Service Delivery is told that it is not installed, and the catalog API returns not found.
- After install, the employee’s home shows HR Service Delivery and an Open action.

### US-12. Request an employment verification letter

**Status:** Done

As an employee, I request an employment verification letter, so that HR has a numbered case to work.

**Who:** Employee, after US-11.

**Steps**

1. The employee opens the catalog item “Employment verification letter”.
2. The employee enters a subject and what they need.
3. The system creates the case and opens it.

**Accepted when**

- Subject and description are required.
- The case number is `HRC` plus seven digits, starting at `HRC0001001` and increasing by one for each new case in that instance.
- The state is open.
- The requester is the signed-in employee.
- The center is General HR.
- Pike’s first case is also `HRC0001001`. Numbers do not run across customers.

### US-13. Move the case and exchange notes

**Status:** Partial. An admin can change state and write a work note, and the employee can comment. The story is finished when the HR agent from US-9 is the person who does the HR side.

As an HR agent, I move the employment-verification case forward and leave a work note. As the employee, I reply with a comment, so that the letter request has a visible conversation and a private HR note.

**Who:** HR agent and the employee who requested the letter.

**Accepted when**

- The agent can set the state to in progress and then to closed.
- The employee sees each state change on their case.
- The employee’s comment shows the author’s name and the text to both the employee and the agent.
- The work note shows to the agent and the admin, and does not show to the employee.
- Closing the case does not delete the comments or the work notes.

### US-14. Start onboarding for one employee

**Status:** Partial. An admin can start it. The story is finished when an HR agent can start it for a person in the instance.

As an HR agent, I start onboarding for one employee, so that the new hire has a parent case and the four setup tasks.

**Who:** HR agent or admin.

**Steps**

1. The agent chooses a person who belongs to this instance.
2. The system creates a parent case titled Onboarding, opened for that person.
3. The system creates four tasks under it: Complete HR profile, Set up payroll, Manager welcome, and Facilities request.

**Accepted when**

- The parent and each task have their own case numbers.
- The employee sees the parent in their own requests and can open the four tasks.
- Another employee does not see this onboarding.
- The agent can set each task’s state.
- Choosing a person from another instance is refused.

## Milestone 5. Deploy it

### US-15. Run on PostgreSQL

**Status:** Open

As an operator of the service, I run the API and the web app against PostgreSQL, so that a restart keeps the customers and the cases.

**Who:** The person deploying the release.

**Accepted when**

- The server is configured to use an external PostgreSQL database.
- Starting the API applies every migration, including the tables for customers, subscriptions, people, and HR cases.
- Stopping and starting the API keeps Harbor, the people, and the cases.
- The developer laptop may still use the temporary database. That mode is not the live configuration.

### US-16. Sign in on the deployed address

**Status:** Open

As a customer admin and as an employee, I sign in on the deployed address, so that we do not depend on a developer’s machine.

**Who:** Operator, customer admin, and employee.

**Accepted when**

- The deployed site serves Instance Manager at its operator sign-in path and the customer instance at the customer sign-in path.
- The customer sign-in includes the instance slug from US-7.
- A session started on that address still works after the browser follows a link inside the app.
- Signing out on either door ends that session.

### US-17. Pass the Harbor rehearsal

**Status:** Open

As the team, we run the Harbor rehearsal on the deployed server and record the result, so that the release is proven as one story rather than as separate screens.

**Who:** One operator, then Harbor’s admin, Harbor’s employee, and Harbor’s HR agent.

**Script**

1. The operator creates Harbor, instance Harbor Production, admin `harbor.admin`, subscription containing only HR Service Delivery.
2. The admin signs in and creates employee `alex` and HR agent `ravi`.
3. The admin puts `ravi` in the group HR General and gives that group the HR agent role.
4. The admin installs HR Service Delivery.
5. `alex` signs in with the Harbor slug and submits an employment verification letter.
6. `ravi` opens the queue, sets the case to in progress, and adds a work note.
7. `alex` sees the new state, does not see the work note, and adds a comment.
8. `ravi` starts onboarding for `alex` and sees the parent plus four tasks.
9. A person from another customer cannot open Harbor’s case.

**Accepted when**

- Every step above succeeds on the deployed address.
- The result is written down: the case number, who signed in, and the date.

### US-18. Tell a live server from a developer machine

**Status:** Open

As an operator, I can tell a live instance from a developer machine, so that we do not rehearse against data that disappears on restart.

**Who:** Operator of the service.

**Accepted when**

- The live configuration names the external database and the operator account.
- The live process does not start the temporary database that is built into the developer run.
- The Harbor rehearsal record from US-17 names the address that was used.

## Order of work

1. Write the remaining five documents from this file.
2. Build US-4, US-5, US-6, and US-7.
3. Finish US-8, US-9, US-10, US-13, and US-14 on those roles.
4. Build US-15 and US-16, then run US-17 and record US-18.
5. Stop. That rehearsal is the release.

## After go-live

New milestones get their own user stories, and each story can grow tasks. They are not part of the path to the first release.

| Later milestone | First story it will hold |
| --- | --- |
| Approvals, notifications, and SLAs | An employment letter waits for HR approval and tells the employee when it is done. |
| Development and test instances | Harbor can change a form away from production and promote it. |
| One database per instance | Creating a customer provisions that customer’s own database. |
| IT Service Management | An employee reports an incident to a service-desk group. |
| CMDB, ITAM, ITOM, and the other suites | Each one installs as a package on the same people. |
