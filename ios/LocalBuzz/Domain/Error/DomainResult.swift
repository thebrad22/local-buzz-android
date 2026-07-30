import Foundation

/// Every repository method that can fail returns this instead of throwing —
/// mirrors Android's `DomainResult` sealed interface. Swift's own `Result`
/// type isn't used directly so call sites read identically to the Android
/// source during the parity port (`DomainResult.Success`/`.Failure` instead
/// of `.success`/`.failure`), and so `DomainError` stays the sole failure
/// channel without `Error`-protocol boilerplate.
enum DomainResult<T> {
    case success(T)
    case failure(DomainError)

    var value: T? {
        if case let .success(value) = self { return value }
        return nil
    }

    var error: DomainError? {
        if case let .failure(error) = self { return error }
        return nil
    }

    @discardableResult
    func onSuccess(_ action: (T) -> Void) -> DomainResult<T> {
        if case let .success(value) = self { action(value) }
        return self
    }

    @discardableResult
    func onFailure(_ action: (DomainError) -> Void) -> DomainResult<T> {
        if case let .failure(error) = self { action(error) }
        return self
    }

    func map<R>(_ transform: (T) -> R) -> DomainResult<R> {
        switch self {
        case let .success(value): return .success(transform(value))
        case let .failure(error): return .failure(error)
        }
    }
}
