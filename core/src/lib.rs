//! محفوظ — نواة الجدولة: تباعد ١/٣/٧/١٦، التلخبط يرجع لبكرة.
//!
//! UniFFI surface (bottom of file): stateless `SpotState` record + free
//! functions wrapping the logic above, so Kotlin keeps owning its mutable
//! `Spot` (label/reason stay UI-side) and only delegates scheduling math.

uniffi::setup_scaffolding!();

pub const INTERVALS: [i64; 4] = [1, 3, 7, 16];

#[derive(Debug, Clone, PartialEq)]
pub struct Spot {
    pub id: String,
    pub stage: usize, // 0..=3 index into INTERVALS, 4 = ثابت
    pub due_day: i64, // epoch day
    pub stumbles: u32,
    pub heard: bool, // سمعه معلم/متقن
}

impl Spot {
    pub fn new(id: &str, today: i64) -> Self {
        Self { id: id.into(), stage: 0, due_day: today + INTERVALS[0], stumbles: 0, heard: false }
    }
    /// نجح في الاسترجاع: يتقدم مرحلة، أو يثبت بعد آخر مرحلة.
    pub fn succeed(&mut self, today: i64) {
        if self.stage < INTERVALS.len() {
            self.stage += 1;
        }
        if self.stage < INTERVALS.len() {
            self.due_day = today + INTERVALS[self.stage];
        } else {
            self.due_day = today + 30; // تثبيت شهري هادئ
        }
    }
    /// تلخبط: يرجع الموضع لبكرة وينزل مرحلة.
    pub fn stumble(&mut self, today: i64) {
        self.stumbles += 1;
        self.stage = self.stage.saturating_sub(1);
        self.due_day = today + 1;
    }
    pub fn is_due(&self, today: i64) -> bool { self.due_day <= today }
    pub fn is_consolidated(&self) -> bool { self.stage >= INTERVALS.len() }
}

/// ترتيب المراجعة: من المعلم أولًا، ثم التلخبط، ثم حان وقتها. بلا عداد متأخرات.
pub fn review_order(spots: &mut Vec<Spot>, today: i64) {
    spots.retain(|s| s.is_due(today));
    spots.sort_by_key(|s| {
        let rank = if s.heard { 0 } else if s.stumbles > 0 { 1 } else { 2 };
        (rank, s.due_day)
    });
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn spacing_progression() {
        let mut s = Spot::new("yusuf-4", 100);
        assert_eq!(s.due_day, 101);
        s.succeed(101); assert_eq!(s.due_day, 104);
        s.succeed(104); assert_eq!(s.due_day, 111);
        s.succeed(111); assert_eq!(s.due_day, 127);
        s.succeed(127); assert!(s.is_consolidated());
    }
    #[test]
    fn stumble_returns_tomorrow_and_drops_stage() {
        let mut s = Spot::new("yusuf-5", 0);
        s.succeed(1); s.succeed(4);
        assert_eq!(s.stage, 2);
        s.stumble(10);
        assert_eq!(s.due_day, 11);
        assert_eq!(s.stage, 1);
        assert_eq!(s.stumbles, 1);
    }
    #[test]
    fn review_order_teacher_first() {
        let mut v = vec![
            Spot { id: "due".into(), stage: 0, due_day: 5, stumbles: 0, heard: false },
            Spot { id: "stumbled".into(), stage: 0, due_day: 5, stumbles: 2, heard: false },
            Spot { id: "teacher".into(), stage: 0, due_day: 5, stumbles: 0, heard: true },
            Spot { id: "future".into(), stage: 0, due_day: 99, stumbles: 0, heard: true },
        ];
        review_order(&mut v, 5);
        let ids: Vec<_> = v.iter().map(|s| s.id.as_str()).collect();
        assert_eq!(ids, ["teacher", "stumbled", "due"]);
    }
}

// ---------------------------------------------------------------------------
// UniFFI exported surface. stage/stumbles are i32 (Kotlin Int) to map 1:1
// onto the app's existing Spot fields; negatives are clamped to 0 on entry.
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct SpotState {
    pub id: String,
    pub stage: i32, // 0..=3 index into intervals, 4 = ثابت
    pub due_day: i64, // epoch day
    pub stumbles: i32,
    pub heard: bool,
}

impl From<&Spot> for SpotState {
    fn from(s: &Spot) -> Self {
        Self {
            id: s.id.clone(),
            stage: s.stage.min(i32::MAX as usize) as i32,
            due_day: s.due_day,
            stumbles: s.stumbles.min(i32::MAX as u32) as i32,
            heard: s.heard,
        }
    }
}

impl From<&SpotState> for Spot {
    fn from(s: &SpotState) -> Self {
        Self {
            id: s.id.clone(),
            stage: s.stage.max(0) as usize,
            due_day: s.due_day,
            stumbles: s.stumbles.max(0) as u32,
            heard: s.heard,
        }
    }
}

/// [1, 3, 7, 16]
#[uniffi::export]
pub fn intervals() -> Vec<i64> {
    INTERVALS.to_vec()
}

#[uniffi::export]
pub fn new_spot(id: String, today: i64) -> SpotState {
    SpotState::from(&Spot::new(&id, today))
}

/// نجح في الاسترجاع — returns the updated state (input unchanged).
#[uniffi::export]
pub fn spot_succeed(spot: SpotState, today: i64) -> SpotState {
    let mut s = Spot::from(&spot);
    s.succeed(today);
    SpotState::from(&s)
}

/// تلخبط: يرجع لبكرة وينزل مرحلة — returns the updated state.
#[uniffi::export]
pub fn spot_stumble(spot: SpotState, today: i64) -> SpotState {
    let mut s = Spot::from(&spot);
    s.stumble(today);
    SpotState::from(&s)
}

#[uniffi::export]
pub fn spot_is_due(spot: SpotState, today: i64) -> bool {
    Spot::from(&spot).is_due(today)
}

#[uniffi::export]
pub fn spot_is_consolidated(spot: SpotState) -> bool {
    Spot::from(&spot).is_consolidated()
}

/// Due spots only, ordered: teacher-heard first, then stumbled, then due.
#[uniffi::export]
pub fn due_review_order(spots: Vec<SpotState>, today: i64) -> Vec<SpotState> {
    let mut v: Vec<Spot> = spots.iter().map(Spot::from).collect();
    review_order(&mut v, today);
    v.iter().map(SpotState::from).collect()
}

#[cfg(test)]
mod uniffi_surface_tests {
    use super::*;
    #[test]
    fn exported_layer_matches_core() {
        assert_eq!(intervals(), vec![1, 3, 7, 16]);
        let s = new_spot("yusuf-4".into(), 100);
        assert_eq!((s.stage, s.due_day, s.stumbles, s.heard), (0, 101, 0, false));
        let s = spot_succeed(s, 101);
        assert_eq!((s.stage, s.due_day), (1, 104));
        let s = spot_stumble(s, 102);
        assert_eq!((s.stage, s.due_day, s.stumbles), (0, 103, 1));
        assert!(!spot_is_due(s.clone(), 102));
        assert!(spot_is_due(s.clone(), 103));
        assert!(!spot_is_consolidated(s));
        let done = SpotState { id: "x".into(), stage: 4, due_day: 0, stumbles: 0, heard: false };
        assert!(spot_is_consolidated(done));
    }
    #[test]
    fn exported_review_order_teacher_first_and_clamps() {
        let mk = |id: &str, due: i64, st: i32, heard: bool| SpotState {
            id: id.into(), stage: -1, due_day: due, stumbles: st, heard,
        };
        let out = due_review_order(
            vec![mk("due", 5, 0, false), mk("stumbled", 5, 2, false),
                 mk("teacher", 5, 0, true), mk("future", 99, 0, true)],
            5,
        );
        let ids: Vec<_> = out.iter().map(|s| s.id.as_str()).collect();
        assert_eq!(ids, ["teacher", "stumbled", "due"]);
        assert!(out.iter().all(|s| s.stage == 0)); // -1 clamped
    }
}
