//! محفوظ — نواة الجدولة: تباعد ١/٣/٧/١٦، التلخبط يرجع لبكرة.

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
