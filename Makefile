.PHONY: db-up db-down backend-up backend-down backend-logs backend-run backend-test simulator-up simulator-down simulator-logs simulator-seed simulator-seed-demo simulator-restore simulator-list simulator-remove simulator-set mobile-up mobile-down mobile-logs
db-up:
	docker compose --env-file .env -f backend/compose.yml up -d dronewatch-postgres

db-down:
	docker compose --env-file .env -f backend/compose.yml down

backend-up:
	docker compose --env-file .env -f backend/compose.yml up -d --build

backend-down:
	docker compose --env-file .env -f backend/compose.yml down

backend-logs:
	docker compose --env-file .env -f backend/compose.yml logs -f dronewatch-backend-api

backend-run:
	set -a; . ./.env; set +a; cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local

backend-test:
	cd backend && ./mvnw test

mobile-up:
	docker compose --env-file .env -f backend/compose.yml up -d --build dronewatch-mobile

mobile-down:
	docker compose --env-file .env -f backend/compose.yml stop dronewatch-mobile

mobile-logs:
	docker compose --env-file .env -f backend/compose.yml logs -f dronewatch-mobile

simulator-up:
	docker compose --env-file .env -f backend/compose.yml up -d --build dronewatch-simulator

simulator-down:
	docker compose --env-file .env -f backend/compose.yml stop dronewatch-simulator

simulator-logs:
	docker compose --env-file .env -f backend/compose.yml logs -f dronewatch-simulator

simulator-seed:
	set -a; . ./.env; set +a; docker compose --env-file .env -f backend/compose.yml run --rm -e DEMO_ADMIN_EMAIL -e DEMO_ADMIN_PASSWORD dronewatch-simulator seed "$(FLEET)" "$(COUNT)" "$(PREFIX)"

simulator-seed-demo:
	set -a; . ./.env; set +a; docker compose --env-file .env -f backend/compose.yml run --rm -e DEMO_ADMIN_EMAIL -e DEMO_ADMIN_PASSWORD -e DEVICE_KEY_IST_01 -e DEVICE_KEY_IST_02 -e DEVICE_KEY_IST_03 -e DEVICE_KEY_IST_04 -e DEVICE_KEY_IST_05 -e DEVICE_KEY_IST_06 -e DEVICE_KEY_IST_07 -e DEVICE_KEY_IST_08 -e DEVICE_KEY_IST_09 -e DEVICE_KEY_IST_10 dronewatch-simulator seed-demo "$(if $(FLEET),$(FLEET),IST-01)"

simulator-restore:
	set -a; . ./.env; set +a; docker compose --env-file .env -f backend/compose.yml run --rm -e DEMO_ADMIN_EMAIL -e DEMO_ADMIN_PASSWORD dronewatch-simulator restore "$(FLEET)" "$(NAME)"

simulator-list:
	docker compose --env-file .env -f backend/compose.yml run --rm dronewatch-simulator list

simulator-remove:
	docker compose --env-file .env -f backend/compose.yml run --rm dronewatch-simulator remove "$(NAME)"

simulator-set:
	docker compose --env-file .env -f backend/compose.yml run --rm dronewatch-simulator set "$(NAME)" "$(FIELD)" "$(VALUE)"
