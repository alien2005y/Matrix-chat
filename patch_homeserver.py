# Applies the local test settings to the generated Synapse config.
# Runs inside the Synapse container: python /patch_homeserver.py
import yaml

path = "/data/homeserver.yaml"
with open(path) as f:
    cfg = yaml.safe_load(f)

cfg["database"] = {
    "name": "psycopg2",
    "args": {
        "user": "synapse",
        "password": "localtest123",
        "database": "synapse",
        "host": "postgres",
        "cp_min": 5,
        "cp_max": 10,
    },
}
cfg["enable_registration"] = False
cfg["encryption_enabled_by_default_for_room_type"] = "all"
cfg["federation_domain_whitelist"] = []
cfg["allow_guest_access"] = False
cfg["report_stats"] = False
cfg["max_upload_size"] = "50M"

for listener in cfg.get("listeners", []):
    if listener.get("port") == 8008:
        listener["bind_addresses"] = ["0.0.0.0"]

with open(path, "w") as f:
    yaml.safe_dump(cfg, f, sort_keys=False, allow_unicode=True)

print("homeserver.yaml patched")
