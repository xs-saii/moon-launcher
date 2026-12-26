use serde::Serialize;
use tokio::sync::broadcast;

#[derive(Clone, Debug)]
pub struct LauncherEvent {
    pub name: String,
    pub payload: serde_json::Value,
}

#[derive(Clone)]
pub struct EventBus {
    tx: broadcast::Sender<LauncherEvent>,
}

impl EventBus {
    pub fn new() -> Self {
        let (tx, _) = broadcast::channel(512);
        Self { tx }
    }

    pub fn subscribe(&self) -> broadcast::Receiver<LauncherEvent> {
        self.tx.subscribe()
    }

    pub fn emit<S: Serialize>(&self, event: &str, payload: S) -> Result<(), String> {
        let val = serde_json::to_value(payload).map_err(|e| e.to_string())?;
        let _ = self.tx.send(LauncherEvent {
            name: event.to_string(),
            payload: val,
        });
        Ok(())
    }
}

impl Default for EventBus {
    fn default() -> Self {
        Self::new()
    }
}
