//! The locale rules, free of file access: `main.rs` feeds them the real files, the crate's unit
//! tests small examples.
use std::collections::{BTreeMap, BTreeSet};

pub type Table = BTreeMap<String, String>;

#[derive(Default, Debug)]
pub struct Found {
    /// Each one fails the build.
    pub errors: Vec<String>,
    /// Keys no source file names: a warning.
    pub unused: Vec<String>,
}

/// `sources`: (path shown in errors, content). An error is
/// - a key that only one of `id.json` and `en.json` has,
/// - a key whose `{placeholders}` differ between the two languages,
/// - `t!("key")` / `tf!("key", …)` with a key that is in neither file,
/// - `t!` for a text with placeholders, or `tf!` passing other names than the text has.
pub fn check(id: &Table, en: &Table, sources: &[(String, String)]) -> Found {
    let mut errors = Vec::new();
    for k in id.keys().filter(|k| !en.contains_key(*k)) {
        errors.push(format!("locales: key \"{k}\" ada di id.json tapi tidak ada di en.json"));
    }
    for k in en.keys().filter(|k| !id.contains_key(*k)) {
        errors.push(format!("locales: key \"{k}\" ada di en.json tapi tidak ada di id.json"));
    }
    for (k, v) in id {
        if let Some(e) = en.get(k) {
            let (a, b) = (placeholders(v), placeholders(e));
            if a != b {
                errors.push(format!("locales: placeholder \"{k}\" beda — id {a:?}, en {b:?}"));
            }
        }
    }
    for (path, src) in sources {
        for call in macro_calls(src) {
            let at = format!("{path}:{}", call.line);
            let Some(text) = id.get(&call.key) else {
                errors.push(format!("{at}: key \"{}\" tidak ada di locales/*.json", call.key));
                continue;
            };
            let want = placeholders(text);
            if !call.formatted && !want.is_empty() {
                errors
                    .push(format!("{at}: \"{}\" punya placeholder {want:?} — pakai tf!", call.key));
            }
            if call.formatted && call.args != want {
                errors.push(format!(
                    "{at}: tf!(\"{}\") mengirim {:?}, teksnya butuh {want:?}",
                    call.key, call.args
                ));
            }
        }
    }
    let used = |k: &str| sources.iter().any(|(_, src)| src.contains(&format!("\"{k}\"")));
    let unused = id.keys().filter(|k| !used(k)).cloned().collect();
    Found { errors, unused }
}

/// `{name}` placeholders of a text.
fn placeholders(text: &str) -> BTreeSet<String> {
    let mut out = BTreeSet::new();
    let mut rest = text;
    while let Some(a) = rest.find('{') {
        let Some(b) = rest[a..].find('}') else { break };
        let name = &rest[a + 1..a + b];
        if is_ident(name) {
            out.insert(name.to_string());
        }
        rest = &rest[a + b + 1..];
    }
    out
}

fn is_ident(s: &str) -> bool {
    let mut c = s.chars();
    c.next().is_some_and(|f| f.is_ascii_alphabetic() || f == '_')
        && c.all(|x| x.is_ascii_alphanumeric() || x == '_')
}

struct Call {
    line: usize,
    key: String,
    formatted: bool,
    args: BTreeSet<String>,
}

/// Every `t!("key")` / `tf!("key", name = …)` outside `//` comments.
fn macro_calls(src: &str) -> Vec<Call> {
    let b = src.as_bytes();
    let mut out = Vec::new();
    let mut i = 0;
    while i < b.len() {
        let (formatted, len) = if b[i..].starts_with(b"tf!(") {
            (true, 4)
        } else if b[i..].starts_with(b"t!(") {
            (false, 3)
        } else {
            i += 1;
            continue;
        };
        let ident_before = i > 0 && (b[i - 1].is_ascii_alphanumeric() || b[i - 1] == b'_');
        let line_start = src[..i].rfind('\n').map_or(0, |p| p + 1);
        let comment = in_line_comment(&src[line_start..i]);
        let mut j = i + len;
        while j < b.len() && b[j].is_ascii_whitespace() {
            j += 1;
        }
        if ident_before || comment || j >= b.len() || b[j] != b'"' {
            i += len;
            continue;
        }
        let Some(end) = src[j + 1..].find('"') else { break };
        let key = src[j + 1..j + 1 + end].to_string();
        let mut k = j + 1 + end + 1;
        // The arguments up to the matching `)`, split at top-level commas.
        let (mut depth, mut part, mut parts) = (0i32, String::new(), Vec::new());
        while k < b.len() {
            let c = b[k] as char;
            match c {
                '"' => {
                    let close = src[k + 1..].find('"').map_or(b.len(), |p| k + 1 + p);
                    part.push_str(&src[k..=close.min(b.len() - 1)]);
                    k = close + 1;
                    continue;
                }
                '(' | '[' | '{' => depth += 1,
                ')' if depth == 0 => break,
                ')' | ']' | '}' => depth -= 1,
                ',' if depth == 0 => {
                    parts.push(std::mem::take(&mut part));
                    k += 1;
                    continue;
                }
                _ => {}
            }
            part.push(c);
            k += 1;
        }
        parts.push(part);
        let args = parts
            .iter()
            .filter_map(|p| p.split_once('=').map(|(n, _)| n.trim().to_string()))
            .filter(|n| is_ident(n))
            .collect();
        out.push(Call { line: src[..i].matches('\n').count() + 1, key, formatted, args });
        // Continue right after the key, not after the arguments: a `t!` nested in a `tf!`
        // argument is a call of its own and must be checked too.
        i = j + 1 + end + 1;
    }
    out
}

/// Whether `prefix` (the start of a line up to a macro call) opens a `//` comment outside a
/// string literal, e.g. `foo(); // t!("x")`.
fn in_line_comment(prefix: &str) -> bool {
    let b = prefix.as_bytes();
    let (mut i, mut in_str) = (0, false);
    while i < b.len() {
        match b[i] {
            b'\\' if in_str => i += 1,
            b'"' => in_str = !in_str,
            b'/' if !in_str && b.get(i + 1) == Some(&b'/') => return true,
            _ => {}
        }
        i += 1;
    }
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    fn table(rows: &[(&str, &str)]) -> Table {
        rows.iter().map(|(k, v)| (k.to_string(), v.to_string())).collect()
    }

    /// The result for one source file, with the same texts in both languages.
    fn check_code(rows: &[(&str, &str)], code: &str) -> Found {
        let t = table(rows);
        check(&t, &t, &[("a.rs".into(), code.into())])
    }

    #[test]
    fn matching_files_and_calls_pass() {
        let f = check_code(
            &[("a.plain", "Halo"), ("a.version", "Versi {v}")],
            r#"t!("a.plain"); tf!("a.version", v = x.y(1, 2));"#,
        );
        assert!(f.errors.is_empty() && f.unused.is_empty(), "{f:?}");
    }

    #[test]
    fn a_key_in_only_one_language_is_an_error() {
        let (both, extra) = (table(&[("a", "x")]), table(&[("a", "x"), ("b", "y")]));
        let code = [("a.rs".to_string(), r#"t!("a") "b""#.to_string())];
        let e = check(&extra, &both, &code).errors;
        assert!(e.len() == 1 && e[0].contains("tidak ada di en.json"), "{e:?}");
        let e = check(&both, &extra, &code).errors;
        assert!(e.len() == 1 && e[0].contains("tidak ada di id.json"), "{e:?}");
    }

    #[test]
    fn placeholders_must_agree_between_languages() {
        let (id, en) = (table(&[("a", "{n} file")]), table(&[("a", "{count} files")]));
        let e = check(&id, &en, &[("a.rs".into(), r#"tf!("a", n = 1)"#.into())]).errors;
        assert!(e.len() == 1 && e[0].contains("placeholder"), "{e:?}");
    }

    #[test]
    fn an_unknown_key_is_reported_with_its_line() {
        let e = check_code(&[], "fn f() {\n    t!(\"no.such.key\");\n}").errors;
        assert!(e.len() == 1 && e[0].starts_with("a.rs:2:"), "{e:?}");
    }

    #[test]
    fn t_and_tf_must_fit_the_text() {
        let rows = [("a", "Versi {v}")];
        assert_eq!(check_code(&rows, r#"t!("a")"#).errors.len(), 1, "t! cannot fill {{v}}");
        assert_eq!(check_code(&rows, r#"tf!("a", w = 1)"#).errors.len(), 1, "wrong name");
        assert_eq!(check_code(&rows, r#"tf!("a", v = 1, w = 2)"#).errors.len(), 1, "one too many");
    }

    #[test]
    fn a_call_nested_in_an_argument_is_checked_too() {
        let e = check_code(&[("a", "Gagal: {e}")], r#"tf!("a", e = t!("missing"))"#).errors;
        assert!(e.len() == 1 && e[0].contains("missing"), "{e:?}");
    }

    #[test]
    fn comments_and_other_macros_are_ignored() {
        let code = "// t!(\"x\")\nlet u = \"http://a\"; format!(\"y\"); assert!(\"z\");";
        assert!(check_code(&[], code).errors.is_empty());
        // A `//` inside a string does not start a comment.
        assert_eq!(check_code(&[], r#"f("http://a", t!("x"))"#).errors.len(), 1);
    }

    #[test]
    fn a_key_no_file_names_is_unused() {
        assert_eq!(check_code(&[("a", "x"), ("b", "y")], r#"t!("a")"#).unused, ["b"]);
    }
}
