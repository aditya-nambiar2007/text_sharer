fn main() {
  if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows")
    && std::env::var("CARGO_CFG_TARGET_ENV").as_deref() == Ok("gnu")
  {
    // Prevent MinGW ld from exporting all symbols in the cdylib and exceeding the PE 65,535 ordinal limit.
    println!("cargo:rustc-cdylib-link-arg=-Wl,--exclude-all-symbols");
  }
  tauri_build::build()
}
