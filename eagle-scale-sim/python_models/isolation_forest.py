import sys
import json
import numpy as np
from sklearn.ensemble import IsolationForest


def detect_anomaly(current_features_json, history_json):
    """Detect if current data point is anomalous using Isolation Forest."""
    current = json.loads(current_features_json)
    history = json.loads(history_json)

    if len(history) < 100:  # Need enough data to train
        return {"score": 0.0, "is_anomaly": False}

    X_train = np.array(history)  # Each row: [lambda, dlambda, hour, day]

    model = IsolationForest(
        n_estimators=100,
        contamination=0.01,
        random_state=42
    )
    model.fit(X_train)

    X_test = np.array([current])
    raw_score = model.decision_function(X_test)[0]

    # Convert to [0, 1] range (higher = more anomalous)
    score = max(0.0, min(1.0, 0.5 - raw_score))

    return {
        "score": float(score),
        "is_anomaly": score > 0.7
    }


if __name__ == "__main__":
    current_json = sys.argv[1]
    history_json = sys.argv[2]
    result = detect_anomaly(current_json, history_json)
    print(json.dumps(result))
