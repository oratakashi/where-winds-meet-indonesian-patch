//! What the user has to be told. One incident is one notification: it opens when the game
//! replaced patched files and is updated in place until the patch is back.
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, BTreeSet};

/// Incidents kept at most; the app normally acknowledges them long before.
const MAX: usize = 20;

/// Ordered by what matters most to the user: an incident shows its worst file.
#[derive(Serialize, Deserialize, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Debug)]
#[serde(rename_all = "snake_case")]
pub enum FileState {
    /// The patch is back.
    Installed,
    /// The patch is back, but the game was opened meanwhile and may show the old text.
    RestartGame,
    /// Left alone because the guard is paused.
    Paused,
    /// No build for this file version (yet).
    NoMatch,
    /// Installed as soon as the game is closed.
    WaitingForGame,
    Failed,
}

#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct IncidentFile {
    pub state: FileState,
    /// Why, for `no_match` and `failed`.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub detail: String,
}

#[derive(Serialize, Deserialize, Clone, PartialEq, Eq, Debug)]
pub struct Incident {
    pub id: u64,
    /// Goes up with every change, so the app knows when to update its notification.
    pub rev: u32,
    /// Unix seconds it was noticed.
    pub at: u64,
    pub updated_at: u64,
    pub state: FileState,
    pub files: BTreeMap<String, IncidentFile>,
}

impl Incident {
    pub fn is_open(&self) -> bool {
        self.state != FileState::Installed
    }
}

#[derive(Serialize, Deserialize, Default, Debug)]
pub struct Incidents {
    #[serde(default)]
    next_id: u64,
    #[serde(default)]
    list: Vec<Incident>,
    /// Files that were patched in the folder the guard moved away from and whose new copy has
    /// not been judged yet.
    #[serde(default)]
    moved: BTreeSet<String>,
    /// The incident this pass wrote to: both files are normally replaced together.
    #[serde(skip)]
    this_pass: Option<u64>,
    #[serde(skip)]
    dirty: bool,
}

impl Incidents {
    pub fn begin_pass(&mut self) {
        self.this_pass = None;
    }

    pub fn list(&self) -> &[Incident] {
        &self.list
    }

    /// Whether something changed since the last [`Incidents::saved`].
    pub fn is_dirty(&self) -> bool {
        self.dirty
    }

    pub fn saved(&mut self) {
        self.dirty = false;
    }

    /// The game now uses other copies of these files.
    pub fn set_moved(&mut self, names: impl IntoIterator<Item = String>) {
        let before = self.moved.len();
        self.moved.extend(names);
        self.dirty |= self.moved.len() != before;
    }

    pub fn is_moved(&self, name: &str) -> bool {
        self.moved.contains(name)
    }

    /// It is known what became of the new copy of `name`.
    pub fn move_done(&mut self, name: &str) {
        self.dirty |= self.moved.remove(name);
    }

    /// The incident `name` is still waiting in.
    pub fn is_pending(&self, name: &str) -> bool {
        self.list.last().is_some_and(|i| i.is_open() && i.files.contains_key(name))
    }

    /// Record where `name` stands, in the open incident or a new one. Whether that is news.
    pub fn set(&mut self, now: u64, name: &str, state: FileState, detail: &str) -> bool {
        let joins = self.list.last().is_some_and(|i| i.is_open() || Some(i.id) == self.this_pass);
        if !joins {
            // Never 0: `ack` of 0 means nothing.
            self.next_id += 1;
            self.list.push(Incident {
                id: self.next_id,
                rev: 0,
                at: now,
                updated_at: now,
                state,
                files: BTreeMap::new(),
            });
            if self.list.len() > MAX {
                self.list.remove(0);
            }
        }
        let i = self.list.last_mut().expect("pushed above");
        self.this_pass = Some(i.id);
        let file = IncidentFile { state, detail: detail.to_string() };
        let news = i.files.get(name) != Some(&file);
        if news {
            i.files.insert(name.to_string(), file);
            touch(i, now);
            self.dirty = true;
        }
        news
    }

    /// The game was closed: a file installed too late for it is simply installed now.
    pub fn game_closed(&mut self, now: u64) {
        for i in &mut self.list {
            let mut changed = false;
            for f in i.files.values_mut().filter(|f| f.state == FileState::RestartGame) {
                f.state = FileState::Installed;
                changed = true;
            }
            if changed {
                touch(i, now);
                self.dirty = true;
            }
        }
    }

    /// The app showed everything up to `up_to`. Open incidents stay: they will still change.
    pub fn ack(&mut self, up_to: u64) {
        let before = self.list.len();
        self.list.retain(|i| i.id > up_to || i.is_open());
        self.dirty |= self.list.len() != before;
    }

    /// The user took the patch off: nothing is waiting any more.
    pub fn drop_open(&mut self) {
        let before = self.list.len();
        self.list.retain(|i| !i.is_open());
        self.dirty |= self.list.len() != before || !self.moved.is_empty();
        self.moved.clear();
    }
}

fn touch(i: &mut Incident, now: u64) {
    i.state = i.files.values().map(|f| f.state).max().unwrap_or(FileState::Installed);
    i.updated_at = now;
    i.rev += 1;
}

#[cfg(test)]
mod tests {
    use super::*;
    use FileState::*;

    #[test]
    fn two_files_replaced_together_are_one_incident() {
        let mut l = Incidents::default();
        l.begin_pass();
        l.set(10, "a", Installed, "");
        l.set(10, "b", Installed, "");
        assert_eq!((l.list().len(), l.list()[0].files.len(), l.list()[0].state), (1, 2, Installed));
        // The next time is a new incident, with a new id.
        l.begin_pass();
        l.set(20, "a", Installed, "");
        assert_eq!(l.list().iter().map(|i| i.id).collect::<Vec<_>>(), [1, 2]);
    }

    #[test]
    fn an_open_incident_is_updated_in_place() {
        let mut l = Incidents::default();
        l.set(10, "a", WaitingForGame, "");
        l.set(10, "b", WaitingForGame, "");
        let rev = l.list()[0].rev;
        assert!(l.is_dirty() && l.is_pending("a"));
        l.saved();
        // Seeing the same thing on every poll changes nothing.
        l.begin_pass();
        l.set(15, "a", WaitingForGame, "");
        assert!(!l.is_dirty());
        assert_eq!((l.list()[0].rev, l.list()[0].updated_at), (rev, 10));
        l.begin_pass();
        l.set(20, "a", Installed, "");
        assert_eq!(l.list()[0].state, WaitingForGame, "b still waits");
        l.set(20, "b", Installed, "");
        let i = &l.list()[0];
        assert_eq!((l.list().len(), i.id, i.at, i.updated_at, i.state), (1, 1, 10, 20, Installed));
        assert!(i.rev > rev && !l.is_pending("a"));
    }

    #[test]
    fn the_worst_file_decides() {
        let mut l = Incidents::default();
        l.set(1, "a", Installed, "");
        l.set(1, "b", Failed, "disk full");
        assert_eq!(l.list()[0].state, Failed);
        assert_eq!(l.list()[0].files["b"].detail, "disk full");
    }

    #[test]
    fn closing_the_game_settles_a_late_install() {
        let mut l = Incidents::default();
        l.set(1, "a", RestartGame, "");
        l.game_closed(5);
        assert_eq!((l.list()[0].state, l.list()[0].updated_at), (Installed, 5));
        l.saved();
        l.game_closed(6);
        assert!(!l.is_dirty());
    }

    #[test]
    fn acknowledged_incidents_go_open_ones_stay() {
        let mut l = Incidents::default();
        for n in 1..=3 {
            l.begin_pass();
            l.set(n, "a", if n == 3 { NoMatch } else { Installed }, "");
        }
        l.ack(1);
        assert_eq!(l.list().iter().map(|i| i.id).collect::<Vec<_>>(), [2, 3]);
        l.ack(99);
        assert_eq!(l.list().iter().map(|i| i.id).collect::<Vec<_>>(), [3]);
        l.drop_open();
        assert!(l.list().is_empty());
    }

    #[test]
    fn ids_continue_after_a_restart_and_the_list_stays_short() {
        let mut l = Incidents::default();
        for n in 0..30 {
            l.begin_pass();
            l.set(n, "a", Installed, "");
        }
        assert_eq!(l.list().len(), MAX);
        let mut l: Incidents = serde_json::from_str(&serde_json::to_string(&l).unwrap()).unwrap();
        l.set(31, "a", Installed, "");
        assert_eq!(l.list().last().unwrap().id, 31);
    }
}
