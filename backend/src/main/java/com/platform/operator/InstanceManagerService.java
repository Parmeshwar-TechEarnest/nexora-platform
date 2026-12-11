package com.platform.operator;

import com.platform.applications.ProductApplication;
import com.platform.auth.SignOnProofs;
import com.platform.catalog.CatalogService;
import com.platform.catalog.LayoutService;
import com.platform.catalog.Names;
import com.platform.domain.ClientAccount;
import com.platform.domain.ClientAccountRepository;
import com.platform.domain.ClientSubscription;
import com.platform.domain.ClientSubscriptionRepository;
import com.platform.domain.PackageVersionRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.directory.RoleCatalog;
import com.platform.properties.PropertyService;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.applications.ReleaseTrack;
import com.platform.tenancy.TenantDatabaseService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class InstanceManagerService {

	private final ClientAccountRepository clientRepository;
	private final ClientSubscriptionRepository subscriptionRepository;
	private final CustomerInstanceRepository instanceRepository;
	private final PlatformUserRepository userRepository;
	private final RoleCatalog roleCatalog;
	private final PasswordEncoder passwordEncoder;
	private final CatalogService catalogService;
	private final LayoutService layoutService;
	private final PackageVersionRepository packageVersionRepository;
	private final PropertyService propertyService;
	private final TenantDatabaseService tenantDatabases;

	public InstanceManagerService(
			ClientAccountRepository clientRepository,
			ClientSubscriptionRepository subscriptionRepository,
			CustomerInstanceRepository instanceRepository,
			PlatformUserRepository userRepository,
			RoleCatalog roleCatalog,
			PasswordEncoder passwordEncoder,
			CatalogService catalogService,
			LayoutService layoutService,
			PackageVersionRepository packageVersionRepository,
			PropertyService propertyService,
			TenantDatabaseService tenantDatabases
	) {
		this.clientRepository = clientRepository;
		this.subscriptionRepository = subscriptionRepository;
		this.instanceRepository = instanceRepository;
		this.userRepository = userRepository;
		this.roleCatalog = roleCatalog;
		this.passwordEncoder = passwordEncoder;
		this.catalogService = catalogService;
		this.layoutService = layoutService;
		this.packageVersionRepository = packageVersionRepository;
		this.propertyService = propertyService;
		this.tenantDatabases = tenantDatabases;
	}

	@Transactional(readOnly = true)
	public List<InstanceResponse> list() {
		return instanceRepository.findAllWithClient().stream()
				.map(instance -> toResponse(instance, adminUsername(instance.getId())))
				.toList();
	}

	@Transactional
	public InstanceResponse create(CreateInstanceRequest request) {
		String slug = Names.code(request.instanceName());
		if (instanceRepository.findBySlug(slug).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An instance with this name already exists");
		}
		String username = request.adminUsername().trim();

		ClientAccount client = new ClientAccount();
		client.setId(UUID.randomUUID());
		client.setName(request.clientName().trim());
		client.setCreatedAt(Instant.now());
		clientRepository.save(client);
		subscriptionRepository.save(subscription(client, request.products()));

		CustomerInstance instance = new CustomerInstance();
		instance.setId(UUID.randomUUID());
		instance.setClient(client);
		instance.setName(request.instanceName().trim());
		instance.setSlug(slug);
		instance.setEnvironment("PRODUCTION");
		instance.setCreatedAt(Instant.now());
		if (Boolean.TRUE.equals(request.dedicatedDatabase())) {
			String databaseName = tenantDatabases.provision(slug);
			instance.setDatabaseName(databaseName);
			tenantDatabases.remember(instance.getId(), databaseName);
		}
		return open(instance, username, request.adminPassword(), request.adminDisplayName().trim());
	}

	@Transactional
	public InstanceResponse createDevelopment(UUID sourceId, CreateDevelopmentRequest request) {
		return copy(sourceId, request, "DEVELOPMENT");
	}

	@Transactional
	public InstanceResponse createUat(UUID sourceId, CreateDevelopmentRequest request) {
		return copy(sourceId, request, "UAT");
	}

	private InstanceResponse copy(UUID sourceId, CreateDevelopmentRequest request, String environment) {
		CustomerInstance source = instanceRepository.findById(sourceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (source.getClient() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This instance has no customer");
		}
		if (!"PRODUCTION".equals(source.getEnvironment())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Create this copy from the production instance");
		}
		String slug = Names.code(request.instanceName());
		if (instanceRepository.findBySlug(slug).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An instance with this name already exists");
		}
		CustomerInstance instance = new CustomerInstance();
		instance.setId(UUID.randomUUID());
		instance.setClient(source.getClient());
		instance.setName(request.instanceName().trim());
		instance.setSlug(slug);
		instance.setEnvironment(environment);
		instance.setPeopleLimit(source.getPeopleLimit());
		instance.setRequestsPerMinute(source.getRequestsPerMinute());
		instance.setStorageLimitMb(source.getStorageLimitMb());
		instance.setSsoEnabled(source.isSsoEnabled());
		if (instance.isSsoEnabled()) {
			instance.setIdentityProviderSecret(SignOnProofs.newSecret());
		}
		instance.setDatabaseName(source.getDatabaseName());
		instance.setReleaseTrack(source.getReleaseTrack() == null || source.getReleaseTrack().isBlank()
				? ReleaseTrack.STABLE
				: source.getReleaseTrack());
		instance.setCreatedAt(Instant.now());
		if (instance.getDatabaseName() != null && !instance.getDatabaseName().isBlank()) {
			tenantDatabases.remember(instance.getId(), instance.getDatabaseName());
		}
		return open(instance, request.adminUsername().trim(), request.adminPassword(), request.adminDisplayName().trim());
	}

	@Transactional
	public InstanceResponse setPeopleLimit(UUID instanceId, Integer peopleLimit) {
		if (peopleLimit != null && peopleLimit < 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "People limit must be at least 1");
		}
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		instance.setPeopleLimit(peopleLimit);
		return toResponse(instance, adminUsername(instance.getId()));
	}

	@Transactional
	public InstanceResponse setRequestLimit(UUID instanceId, Integer requestsPerMinute) {
		if (requestsPerMinute != null && requestsPerMinute < 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request limit must be at least 1");
		}
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		instance.setRequestsPerMinute(requestsPerMinute);
		return toResponse(instance, adminUsername(instance.getId()));
	}

	@Transactional
	public InstanceResponse setStorageLimit(UUID instanceId, Integer storageLimitMb) {
		if (storageLimitMb != null && storageLimitMb < 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Storage limit must be at least 1");
		}
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		instance.setStorageLimitMb(storageLimitMb);
		return toResponse(instance, adminUsername(instance.getId()));
	}

	@Transactional
	public InstanceResponse setReleaseTrack(UUID instanceId, String releaseTrack) {
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		instance.setReleaseTrack(ReleaseTrack.normalize(releaseTrack));
		return toResponse(instance, adminUsername(instance.getId()));
	}

	@Transactional
	public InstanceResponse setSso(UUID instanceId, Boolean enabled) {
		if (enabled == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose whether single sign-on is on");
		}
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		instance.setSsoEnabled(enabled);
		if (enabled && (instance.getIdentityProviderSecret() == null || instance.getIdentityProviderSecret().isBlank())) {
			instance.setIdentityProviderSecret(SignOnProofs.newSecret());
		}
		return toResponse(instance, adminUsername(instance.getId()));
	}

	@Transactional
	public InstanceResponse setModule(UUID instanceId, String code, Boolean enabled) {
		if (enabled == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose whether the module is on");
		}
		String normalized = code == null ? "" : code.trim().toUpperCase();
		if (!knownProduct(normalized)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown product");
		}
		CustomerInstance instance = instanceRepository.findById(instanceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (instance.getClient() == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found");
		}
		ClientSubscription subscription = subscriptionRepository.findByClientId(instance.getClient().getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (enabled) {
			subscription.getProducts().add(normalized);
		} else {
			subscription.getProducts().remove(normalized);
		}
		return toResponse(instance, adminUsername(instance.getId()));
	}

	private boolean knownProduct(String code) {
		if (code.isBlank()) {
			return false;
		}
		if (packageVersionRepository.existsByCode(code)) {
			return true;
		}
		for (ProductApplication application : ProductApplication.values()) {
			if (application.name().equals(code)) {
				return true;
			}
		}
		return false;
	}

	private InstanceResponse open(CustomerInstance instance, String username, String password, String displayName) {
		instanceRepository.save(instance);
		if (userRepository.existsByInstanceIdAndUsername(instance.getId(), username)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That admin username is already used in this instance");
		}
		roleCatalog.ensure(instance);

		PlatformUser admin = new PlatformUser();
		admin.setId(UUID.randomUUID());
		admin.setInstance(instance);
		admin.setUsername(username);
		admin.setPasswordHash(passwordEncoder.encode(password));
		admin.setDisplayName(displayName);
		admin.setEmail(username + "@local");
		admin.setActive(true);
		admin.setRole("ADMIN");
		admin.setCreatedAt(Instant.now());
		roleCatalog.grant(admin, "ADMIN");
		userRepository.save(admin);
		layoutService.ensureStored(catalogService.ensureTask(instance));
		propertyService.ensure(instance);
		return toResponse(instance, admin.getUsername());
	}

	private String adminUsername(UUID instanceId) {
		return userRepository.findFirstByInstanceIdAndRole(instanceId, "ADMIN")
				.map(PlatformUser::getUsername)
				.orElse("");
	}

	private InstanceResponse toResponse(CustomerInstance instance, String adminUsername) {
		String clientName = instance.getClient() == null ? instance.getName() : instance.getClient().getName();
		return new InstanceResponse(
				instance.getId(),
				clientName,
				instance.getName(),
				instance.getSlug(),
				adminUsername,
				products(instance),
				instance.getCreatedAt(),
				instance.getEnvironment() == null ? "PRODUCTION" : instance.getEnvironment(),
				instance.getPeopleLimit(),
				instance.getRequestsPerMinute(),
				instance.getStorageLimitMb(),
				instance.isSsoEnabled(),
				instance.getDatabaseName(),
				instance.getReleaseTrack() == null || instance.getReleaseTrack().isBlank()
						? ReleaseTrack.STABLE
						: instance.getReleaseTrack()
		);
	}

	private ClientSubscription subscription(ClientAccount client, List<String> requested) {
		Set<String> codes = new LinkedHashSet<>();
		for (String code : requested) {
			String normalized = code.trim().toUpperCase();
			if (packageVersionRepository.existsByCode(normalized)) {
				codes.add(normalized);
				continue;
			}
			try {
				codes.add(ProductApplication.fromCode(normalized).name());
			} catch (ResponseStatusException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown product");
			}
		}
		ClientSubscription subscription = new ClientSubscription();
		subscription.setId(UUID.randomUUID());
		subscription.setClient(client);
		subscription.setProducts(codes);
		subscription.setCreatedAt(Instant.now());
		return subscription;
	}

	private List<String> products(CustomerInstance instance) {
		if (instance.getClient() == null) {
			return List.of();
		}
		return subscriptionRepository.findByClientId(instance.getClient().getId())
				.map(subscription -> subscription.getProducts().stream().sorted().toList())
				.orElseGet(List::of);
	}

}
