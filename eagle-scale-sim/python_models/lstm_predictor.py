import sys
import json
import numpy as np
import os

os.environ['TF_CPP_MIN_LOG_LEVEL'] = '3'  # Suppress TF warnings


def train_and_predict(history_json, steps_ahead):
    """Train LSTM on hourly data and predict next value."""
    from tensorflow.keras.models import Sequential
    from tensorflow.keras.layers import LSTM, Dense
    from tensorflow.keras.callbacks import EarlyStopping

    history = json.loads(history_json)

    if len(history) < 48:  # Need at least 2 days of hourly data
        return history[-1]  # Return last value (not enough data)

    # Prepare sequences (use last 168 values if available, else all)
    data = np.array(history[-168:] if len(history) >= 168 else history)

    # Normalize
    data_min, data_max = data.min(), data.max()
    if data_max - data_min < 1:
        return float(data[-1])
    data_norm = (data - data_min) / (data_max - data_min)

    # Create sequences of length 24 (1 day of hourly data)
    seq_len = min(24, len(data_norm) - 1)
    X, y = [], []
    for i in range(len(data_norm) - seq_len):
        X.append(data_norm[i:i+seq_len])
        y.append(data_norm[i+seq_len])
    X = np.array(X).reshape(-1, seq_len, 1)
    y = np.array(y)

    # Build model (lightweight for i3 processor)
    model = Sequential([
        LSTM(32, input_shape=(seq_len, 1), return_sequences=True),
        LSTM(32),
        Dense(1)
    ])
    model.compile(optimizer='adam', loss='mse')

    # Train (quietly, with early stopping)
    model.fit(X, y, epochs=50, batch_size=16, verbose=0,
              callbacks=[EarlyStopping(patience=5, verbose=0)])

    # Predict
    last_seq = data_norm[-seq_len:].reshape(1, seq_len, 1)
    pred_norm = model.predict(last_seq, verbose=0)[0][0]

    # Denormalize
    prediction = pred_norm * (data_max - data_min) + data_min
    return max(0.0, float(prediction))


if __name__ == "__main__":
    history_json = sys.argv[1]
    steps_ahead = int(sys.argv[2]) if len(sys.argv) > 2 else 1
    result = train_and_predict(history_json, steps_ahead)
    print(json.dumps({"prediction": result}))
