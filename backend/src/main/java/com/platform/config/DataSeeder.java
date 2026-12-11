package com.platform.config;

import com.platform.domain.ClientAccount;
import com.platform.domain.ClientAccountRepository;
import com.platform.domain.ClientSubscription;
import com.platform.domain.ClientSubscriptionRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.OperatorUser;
import com.platform.domain.OperatorUserRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.catalog.CatalogService;
import com.platform.catalog.LayoutService;
import com.platform.directory.RoleCatalog;
import com.platform.properties.PropertyService;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Component
public class DataSeeder implements ApplicationRunner {

	private final CustomerInstanceRepository instanceRepository;
	private final ClientAccountRepository clientRepository;
	private final ClientSubscriptionRepository subscriptionRepository;
	private final OperatorUserRepository operatorRepository;
	private final PlatformUserRepository userRepository;
	private final PlatformGroupRepository groupRepository;
	private final RoleCatalog roleCatalog;
	private final PasswordEncoder passwordEncoder;
	private final SeedProperties seedProperties;
	private final CatalogService catalogService;
	private final LayoutService layoutService;
	private final PropertyService propertyService;

	public DataSeeder(
			CustomerInstanceRepository instanceRepository,
			ClientAccountRepository clientRepository,
			ClientSubscriptionRepository subscriptionRepository,
			OperatorUserRepository operatorRepository,
			PlatformUserRepository userRepository,
			PlatformGroupRepository groupRepository,
			RoleCatalog roleCatalog,
			PasswordEncoder passwordEncoder,
			SeedProperties seedProperties,
			CatalogService catalogService,
			LayoutService layoutService,
			PropertyService propertyService
	) {
		this.instanceRepository = instanceRepository;
		this.clientRepository = clientRepository;
		this.subscriptionRepository = subscriptionRepository;
		this.operatorRepository = operatorRepository;
		this.userRepository = userRepository;
		this.groupRepository = groupRepository;
		this.roleCatalog = roleCatalog;
		this.passwordEncoder = passwordEncoder;
		this.seedProperties = seedProperties;
		this.catalogService = catalogService;
		this.layoutService = layoutService;
		this.propertyService = propertyService;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		ensureOperator();
		if (!seedProperties.rehearsal()) {
			maintainExistingCompanies();
			return;
		}
		if (userRepository.existsByUsername(seedProperties.adminUsername())) {
			maintainExistingCompanies();
			return;
		}

		CustomerInstance instance = instanceRepository.findBySlug(seedProperties.instanceSlug())
				.orElseGet(() -> createInstance(seedProperties.instanceName()));

		userRepository.save(user(instance, seedProperties.adminUsername(), seedProperties.adminPassword(), seedProperties.adminDisplayName(), "ADMIN"));
		PlatformUser employee = userRepository.save(user(instance, "employee", "employee123", "Employee User", "USER"));
		userRepository.save(user(instance, "outsider", "outsider123", "Outside User", "USER"));

		PlatformGroup employees = new PlatformGroup();
		employees.setId(UUID.randomUUID());
		employees.setInstance(instance);
		employees.setName("Employees");
		employees.setCreatedAt(Instant.now());
		employees.getMembers().add(employee);
		groupRepository.save(employees);
		maintainExistingCompanies();
	}

	private void maintainExistingCompanies() {
		if (instanceRepository.count() == 0 && userRepository.count() == 0) {
			return;
		}
		backfillClients();
		ensureSubscriptions();
		backfillRoles();
		ensureTasks();
		ensureProperties();
	}

	private void ensureProperties() {
		for (CustomerInstance instance : instanceRepository.findAll()) {
			propertyService.ensure(instance);
		}
	}

	private void ensureTasks() {
		for (CustomerInstance instance : instanceRepository.findAll()) {
			layoutService.ensureStored(catalogService.ensureTask(instance));
		}
	}

	private PlatformUser user(CustomerInstance instance, String username, String password, String displayName, String role) {
		PlatformUser user = new PlatformUser();
		user.setId(UUID.randomUUID());
		user.setInstance(instance);
		user.setUsername(username);
		user.setPasswordHash(passwordEncoder.encode(password));
		user.setDisplayName(displayName);
		user.setEmail(username + "@local");
		user.setActive(true);
		user.setRole(role);
		user.setCreatedAt(Instant.now());
		return user;
	}

	private void ensureOperator() {
		if (operatorRepository.existsByUsername(seedProperties.operatorUsername())) {
			return;
		}
		OperatorUser operator = new OperatorUser();
		operator.setId(UUID.randomUUID());
		operator.setUsername(seedProperties.operatorUsername());
		operator.setPasswordHash(passwordEncoder.encode(seedProperties.operatorPassword()));
		operator.setDisplayName(seedProperties.operatorDisplayName());
		operator.setCreatedAt(Instant.now());
		operatorRepository.save(operator);
	}

	private void backfillClients() {
		for (CustomerInstance instance : instanceRepository.findAll()) {
			if (instance.getClient() == null) {
				instance.setClient(saveClient(instance.getName()));
				instanceRepository.save(instance);
			}
		}
	}

	private ClientAccount saveClient(String name) {
		ClientAccount client = new ClientAccount();
		client.setId(UUID.randomUUID());
		client.setName(name);
		client.setCreatedAt(Instant.now());
		return clientRepository.save(client);
	}

	private void backfillRoles() {
		for (CustomerInstance instance : instanceRepository.findAll()) {
			roleCatalog.ensure(instance);
		}
		for (PlatformUser user : userRepository.findAll()) {
			if (user.getRoles().isEmpty()) {
				roleCatalog.grant(user, "ADMIN".equals(user.getRole()) ? "ADMIN" : "EMPLOYEE");
				userRepository.save(user);
			}
		}
	}

	private void ensureSubscriptions() {
		for (CustomerInstance instance : instanceRepository.findAll()) {
			ClientAccount client = instance.getClient();
			if (client != null && subscriptionRepository.findByClientId(client.getId()).isEmpty()) {
				ClientSubscription subscription = new ClientSubscription();
				subscription.setId(UUID.randomUUID());
				subscription.setClient(client);
				subscription.setProducts(Set.of("HRSD"));
				subscription.setCreatedAt(Instant.now());
				subscriptionRepository.save(subscription);
			}
		}
	}

	private CustomerInstance createInstance(String name) {
		CustomerInstance instance = new CustomerInstance();
		instance.setId(UUID.randomUUID());
		instance.setClient(saveClient(name));
		instance.setName(name);
		instance.setSlug(seedProperties.instanceSlug());
		instance.setEnvironment("PRODUCTION");
		instance.setCreatedAt(Instant.now());
		return instanceRepository.save(instance);
	}

}
