//! Single persistent auxiliary control connection shared by read-only metadata tasks
//! (program polling, activity scan/refresh, session summaries, pane catalog, previews).
//!
//! Keeping one passive (`session.attach_all`) control connection avoids opening a fresh
//! WebSocket + TLS handshake every few seconds while keeping the primary interactive
//! control connection dedicated to low-latency terminal input and control events.

use anyhow::Result;
use rex_core::{
    control::{Control, Trace},
    transport::Endpoint,
};
use serde_json::json;
use std::sync::{
    Arc,
    atomic::{AtomicU64, Ordering},
};
use tokio::sync::{Mutex, OwnedMutexGuard};

pub const HELPER_LABEL: &str = "rex-android-helper";

pub fn is_helper_label(label: &str) -> bool {
    label == HELPER_LABEL
        || label.starts_with("rex-android-rename")
        || label.starts_with("rex-android-close")
        || label.starts_with("rex-android-preview")
        || label.starts_with("rex-android-summary")
        || label.starts_with("rex-android-programs")
        || label.starts_with("rex-android-activity")
        || label.starts_with("rex-android-pane-catalog")
}

#[derive(Clone, Default)]
pub struct HelperPool {
    inner: Arc<Mutex<Option<Control>>>,
    generation: Arc<AtomicU64>,
}

pub struct HelperLease {
    guard: OwnedMutexGuard<Option<Control>>,
    control: Option<Control>,
    reused: bool,
    generation: Arc<AtomicU64>,
    acquired_gen: u64,
}

impl HelperLease {
    pub fn control(&mut self) -> &mut Control {
        self.control.as_mut().expect("helper control active")
    }

    pub fn is_reused(&self) -> bool {
        self.reused
    }

    /// Return the healthy connection to the pool. Dropping a lease without calling
    /// `checkin` (e.g. on cancellation, timeout, or transport error) discards the socket
    /// so the next caller opens a clean connection.
    pub fn checkin(mut self) {
        if self.generation.load(Ordering::Acquire) == self.acquired_gen {
            *self.guard = self.control.take();
        }
    }
}

impl HelperPool {
    pub fn clear(&self) {
        self.generation.fetch_add(1, Ordering::AcqRel);
        if let Ok(mut guard) = self.inner.try_lock() {
            guard.take();
        }
    }

    pub async fn acquire(&self, endpoint: &Endpoint) -> Result<HelperLease> {
        let mut guard = self.inner.clone().lock_owned().await;
        let current_gen = self.generation.load(Ordering::Acquire);
        if let Some(control) = guard.take() {
            return Ok(HelperLease {
                guard,
                control: Some(control),
                reused: true,
                generation: self.generation.clone(),
                acquired_gen: current_gen,
            });
        }
        let mut control = Control::connect(endpoint.clone(), None, Trace::default()).await?;
        control
            .call("client.set_label", json!({"label": HELPER_LABEL}))
            .await?;
        control
            .call("session.attach_all", json!({"event_scope": "session"}))
            .await?;
        let after_gen = self.generation.load(Ordering::Acquire);
        Ok(HelperLease {
            guard,
            control: Some(control),
            reused: false,
            generation: self.generation.clone(),
            acquired_gen: after_gen,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn helper_label_matches_current_and_legacy_names() {
        assert!(is_helper_label(HELPER_LABEL));
        assert!(is_helper_label("rex-android-programs"));
        assert!(is_helper_label("rex-android-activity"));
        assert!(!is_helper_label("rex-android"));
        assert!(!is_helper_label("macbook-pro"));
    }

    #[test]
    fn clear_advances_generation_without_blocking() {
        let pool = HelperPool::default();
        let before = pool.generation.load(Ordering::Acquire);
        pool.clear();
        assert_eq!(pool.generation.load(Ordering::Acquire), before + 1);
    }
}
